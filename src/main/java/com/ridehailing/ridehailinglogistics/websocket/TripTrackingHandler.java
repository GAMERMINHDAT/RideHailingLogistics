package com.ridehailing.ridehailinglogistics.websocket;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

@Component
@RequiredArgsConstructor
public class TripTrackingHandler extends TextWebSocketHandler {

    private final SessionRegistry registry;

    private Long extractDriverId(WebSocketSession session) {
        URI uri = session.getUri();
        if (uri == null) return null;
        String val = UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("driverId");
        return val != null ? Long.parseLong(val) : null;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Long driverId = extractDriverId(session);
        if (driverId == null) {
            session.sendMessage(new TextMessage("{\"error\":\"Thiếu driverId để theo dõi\"}"));
            session.close(CloseStatus.BAD_DATA);
            return;
        }
        registry.addTracker(driverId, session);
        session.sendMessage(new TextMessage("{\"status\":\"TRACKING\",\"driverId\":" + driverId + "}"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long driverId = extractDriverId(session);
        if (driverId != null) registry.removeTracker(driverId, session);
    }
}