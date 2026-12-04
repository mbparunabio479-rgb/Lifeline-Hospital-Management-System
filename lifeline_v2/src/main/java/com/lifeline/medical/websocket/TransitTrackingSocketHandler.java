package com.lifeline.medical.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifeline.medical.model.TransitMission;
import com.lifeline.medical.repository.TransitMissionRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * WebSocket Real-Time Tracking: streams continuous simulated cold-chain
 * transit updates (internal temperature, ETA percentage) to whichever
 * dashboard is watching a given mission.
 *
 * A client connects to /ws/transit-tracking?missionId=<id> and immediately
 * starts receiving one JSON telemetry frame per second until either side
 * disconnects or the simulated transit completes (ETA reaches 100%).
 *
 * The missionId is validated against the transit_missions table before
 * any telemetry is sent — connecting with an ID that doesn't correspond
 * to a real, currently EN_ROUTE mission gets a single error frame and an
 * immediate close, rather than a plausible-looking but entirely made-up
 * stream. (Earlier versions of this handler accepted any string here and
 * just started simulating regardless, which let a typo'd mission ID look
 * exactly like a real cold-chain feed — that's fixed below.)
 *
 * This is intentionally a raw Spring WebSocketHandler rather than STOMP/
 * SockJS messaging, matching the spec's "Java WebSockets" requirement at
 * the lowest practical level rather than wrapping it in a higher-level
 * messaging abstraction.
 */
@Component
public class TransitTrackingSocketHandler extends TextWebSocketHandler {

    private final TransitMissionRepository transitMissionRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4);

    // One simulated telemetry stream per open session.
    private final Map<String, ScheduledFuture<?>> activeStreams = new ConcurrentHashMap<>();
    private final Map<String, MissionTelemetryState> telemetryStates = new ConcurrentHashMap<>();

    public TransitTrackingSocketHandler(TransitMissionRepository transitMissionRepository) {
        this.transitMissionRepository = transitMissionRepository;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String missionIdRaw = extractMissionId(session);

        Long missionId = parseMissionId(missionIdRaw);
        if (missionId == null) {
            sendErrorAndClose(session, "Mission ID '" + missionIdRaw + "' is not a valid number.");
            return;
        }

        Optional<TransitMission> missionOpt = transitMissionRepository.findById(missionId);
        if (missionOpt.isEmpty()) {
            sendErrorAndClose(session, "No transit mission exists with ID " + missionId + ".");
            return;
        }

        TransitMission mission = missionOpt.get();
        if (!"EN_ROUTE".equalsIgnoreCase(mission.getMissionStatus())
                && !"PREPARING".equalsIgnoreCase(mission.getMissionStatus())) {
            sendErrorAndClose(session, "Mission " + missionId + " is " + mission.getMissionStatus()
                + " — no live telemetry to stream.");
            return;
        }

        // Cold-chain assets typically sit between 2-6°C; we start each
        // simulated stream near the low end of that safe band.
        MissionTelemetryState state = new MissionTelemetryState();
        state.temperatureCelsius = 2.0 + Math.random() * 1.5;
        state.etaPercent = 0;
        telemetryStates.put(session.getId(), state);

        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(
            () -> pushTelemetryFrame(session, missionIdRaw),
            0, 1, TimeUnit.SECONDS
        );
        activeStreams.put(session.getId(), future);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        stopStream(session.getId());
    }

    @Override
    public void handleTextMessage(WebSocketSession session, TextMessage message) {
        // Clients may optionally send "RESET" to restart a simulated run,
        // useful for demoing the dashboard without reconnecting.
        if ("RESET".equalsIgnoreCase(message.getPayload().trim())) {
            MissionTelemetryState state = telemetryStates.get(session.getId());
            if (state != null) {
                state.etaPercent = 0;
                state.temperatureCelsius = 2.0 + Math.random() * 1.5;
            }
        }
    }

    private void pushTelemetryFrame(WebSocketSession session, String missionId) {
        try {
            if (!session.isOpen()) {
                stopStream(session.getId());
                return;
            }

            MissionTelemetryState state = telemetryStates.get(session.getId());
            if (state == null) return;

            // Drift temperature gently within the cold-chain safe band
            // (1.5°C - 6.0°C) using a small random walk, then advance ETA.
            double drift = (Math.random() - 0.5) * 0.4;
            state.temperatureCelsius = clamp(state.temperatureCelsius + drift, 1.5, 6.0);
            state.etaPercent = Math.min(100, state.etaPercent + 1 + (int) (Math.random() * 3));

            boolean breach = state.temperatureCelsius > 6.0 || state.temperatureCelsius < 1.0;

            TelemetryFrame frame = new TelemetryFrame(
                missionId,
                round1(state.temperatureCelsius),
                state.etaPercent,
                breach ? "COLD_CHAIN_BREACH" : "SECURE",
                System.currentTimeMillis()
            );

            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(frame)));

            if (state.etaPercent >= 100) {
                stopStream(session.getId());
            }
        } catch (IOException ex) {
            stopStream(session.getId());
        }
    }

    private void stopStream(String sessionId) {
        ScheduledFuture<?> future = activeStreams.remove(sessionId);
        if (future != null) {
            future.cancel(true);
        }
        telemetryStates.remove(sessionId);
    }

    private String extractMissionId(WebSocketSession session) {
        String query = session.getUri() != null ? session.getUri().getQuery() : null;
        if (query == null) return "UNKNOWN";
        for (String param : query.split("&")) {
            String[] pair = param.split("=");
            if (pair.length == 2 && pair[0].equals("missionId")) {
                return pair[1];
            }
        }
        return "UNKNOWN";
    }

    private Long parseMissionId(String raw) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException | NullPointerException ex) {
            return null;
        }
    }

    private void sendErrorAndClose(WebSocketSession session, String reason) {
        try {
            if (session.isOpen()) {
                ErrorFrame error = new ErrorFrame(reason);
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(error)));
                session.close(CloseStatus.NORMAL.withReason("Invalid mission"));
            }
        } catch (IOException ignored) {
            // Session is already gone; nothing further to clean up.
        }
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    /** Mutable per-session telemetry state for the simulated run. */
    private static class MissionTelemetryState {
        double temperatureCelsius;
        int etaPercent;
    }

    /** JSON wire format pushed to connected dashboards. */
    public static class TelemetryFrame {
        public String missionId;
        public double temperatureCelsius;
        public int etaPercent;
        public String coldChainStatus;
        public long timestamp;

        public TelemetryFrame(String missionId, double temperatureCelsius, int etaPercent,
                               String coldChainStatus, long timestamp) {
            this.missionId = missionId;
            this.temperatureCelsius = temperatureCelsius;
            this.etaPercent = etaPercent;
            this.coldChainStatus = coldChainStatus;
            this.timestamp = timestamp;
        }
    }

    /** JSON wire format for a rejected connection (invalid/unknown mission ID). */
    public static class ErrorFrame {
        public boolean error = true;
        public String message;

        public ErrorFrame(String message) {
            this.message = message;
        }
    }
}
