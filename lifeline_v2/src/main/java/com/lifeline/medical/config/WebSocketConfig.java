package com.lifeline.medical.config;

import com.lifeline.medical.websocket.MatchAlertSocketHandler;
import com.lifeline.medical.websocket.TransitTrackingSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final TransitTrackingSocketHandler transitTrackingSocketHandler;
    private final MatchAlertSocketHandler matchAlertSocketHandler;

    public WebSocketConfig(TransitTrackingSocketHandler transitTrackingSocketHandler,
                            MatchAlertSocketHandler matchAlertSocketHandler) {
        this.transitTrackingSocketHandler = transitTrackingSocketHandler;
        this.matchAlertSocketHandler = matchAlertSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // Surgical theater dashboard + courier terminal both connect here to
        // exchange live cold-chain telemetry for a specific transit mission.
        registry.addHandler(transitTrackingSocketHandler, "/ws/transit-tracking")
                .setAllowedOrigins("*");

        // Broadcast channel: every connected surgeon/dispatcher dashboard
        // gets pushed a frame the instant a new specimen is registered and
        // matched against a compatible active admission.
        registry.addHandler(matchAlertSocketHandler, "/ws/match-alerts")
                .setAllowedOrigins("*");
    }
}
