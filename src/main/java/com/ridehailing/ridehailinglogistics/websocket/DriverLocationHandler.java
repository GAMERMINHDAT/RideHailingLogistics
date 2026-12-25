package com.ridehailing.ridehailinglogistics.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ridehailing.ridehailinglogistics.entity.Trip;
import com.ridehailing.ridehailinglogistics.service.DispatchService;
import com.ridehailing.ridehailinglogistics.service.LocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class DriverLocationHandler extends TextWebSocketHandler {

    private final SessionRegistry registry;
    private final LocationService locationService;
    private final DispatchService dispatchService;
    private final ObjectMapper objectMapper;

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
            session.sendMessage(new TextMessage("{\"error\":\"Thiếu driverId trên query string\"}"));
            session.close(CloseStatus.BAD_DATA);
            return;
        }
        registry.registerDriver(driverId, session);
        session.sendMessage(new TextMessage("{\"status\":\"CONNECTED\",\"driverId\":" + driverId + "}"));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        Long driverId = extractDriverId(session);
        if (driverId == null) return;

        JsonNode node = objectMapper.readTree(message.getPayload());
        String msgType = node.has("type") ? node.get("type").asText() : "LOCATION";

        if ("ACCEPT_TRIP".equalsIgnoreCase(msgType) && node.has("tripId")) {
            String tripId = node.get("tripId").asText();
            try {
                Trip accepted = dispatchService.acceptTrip(tripId, driverId);
                registry.sendToDriver(driverId, objectMapper.writeValueAsString(
                        Map.of("type", "TRIP_ACCEPTED", "tripId", accepted.getId(), "status", accepted.getStatus())));
            } catch (Exception ex) {
                registry.sendToDriver(driverId, objectMapper.writeValueAsString(
                        Map.of("type", "ERROR", "message", ex.getMessage())));
            }
            return;
        }

        if (!node.has("lat") || !node.has("lng")) return;

        double lat = node.get("lat").asDouble();
        double lng = node.get("lng").asDouble();
        String status = node.has("status") ? node.get("status").asText() : null;

        locationService.updateDriverLocation(driverId, lat, lng, status);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "DRIVER_LOCATION");
        payload.put("driverId", driverId);
        payload.put("lat", lat);
        payload.put("lng", lng);
        payload.put("status", status != null ? status : "ONLINE");
        String broadcast = objectMapper.writeValueAsString(payload);

        registry.sendToTrackers(driverId, broadcast);
        registry.sendToDriver(driverId, "{\"status\":\"ACK\"}");
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long driverId = extractDriverId(session);
        if (driverId != null) registry.removeDriver(driverId);
    }
}
