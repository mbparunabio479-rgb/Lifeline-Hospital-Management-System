package com.lifeline.medical.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Broadcast channel for "a specimen just became available and one of your
 * active admissions is a compatible match" alerts.
 *
 * Unlike TransitTrackingSocketHandler (one private simulated stream per
 * session, keyed by a specific mission), this handler is a fan-out
 * broadcast: every connected dashboard receives every alert pushed via
 * broadcastMatchAlert(), and the client-side JS filters to its own
 * hospital ID. This mirrors how a real hospital network notification
 * service would work — push to everyone watching, let each client decide
 * whether the alert is relevant to them.
 *
 * AllocationService calls broadcastMatchAlert() the moment a newly
 * registered specimen is matched against compatible active admissions,
 * so connected surgeon dashboards update without a page refresh.
 */
@Component
public class MatchAlertSocketHandler extends TextWebSocketHandler {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, WebSocketSession> connectedSessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        connectedSessions.put(session.getId(), session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        connectedSessions.remove(session.getId());
    }

    /**
     * Pushes one alert frame to every currently-connected dashboard.
     * Called from AllocationService.registerSpecimenAndNotify().
     */
    public void broadcastMatchAlert(MatchAlertFrame frame) {
        try {
            String json = objectMapper.writeValueAsString(frame);
            TextMessage message = new TextMessage(json);

            for (WebSocketSession session : connectedSessions.values()) {
                try {
                    if (session.isOpen()) {
                        session.sendMessage(message);
                    }
                } catch (IOException ignored) {
                    // One dead session shouldn't block delivery to the rest.
                }
            }
        } catch (IOException ignored) {
            // Serialization failure — nothing sensible to do but drop the alert.
        }
    }

    /** JSON wire format pushed to every connected dashboard. */
    public static class MatchAlertFrame {
        public Long itemId;
        public String specimenName;
        public Long admissionId;
        public String patientName;
        public Long hospitalId;
        public double priorityScore;
        public long timestamp;

        public MatchAlertFrame(Long itemId, String specimenName, Long admissionId, String patientName,
                                Long hospitalId, double priorityScore, long timestamp) {
            this.itemId = itemId;
            this.specimenName = specimenName;
            this.admissionId = admissionId;
            this.patientName = patientName;
            this.hospitalId = hospitalId;
            this.priorityScore = priorityScore;
            this.timestamp = timestamp;
        }
    }
}
