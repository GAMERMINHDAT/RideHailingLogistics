package com.ridehailing.ridehailinglogistics.config;

import com.ridehailing.ridehailinglogistics.websocket.DriverLocationHandler;
import com.ridehailing.ridehailinglogistics.websocket.TripTrackingHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final DriverLocationHandler driverLocationHandler;
    private final TripTrackingHandler tripTrackingHandler;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // Driver App gửi GPS: ws://localhost:8080/ws/driver?driverId=1
        registry.addHandler(driverLocationHandler, "/ws/driver")
                .setAllowedOriginPatterns("*");

        // Customer theo dõi chuyến / tài xế: ws://localhost:8080/ws/tracking?tripId=...&driverId=...
        registry.addHandler(tripTrackingHandler, "/ws/tracking")
                .setAllowedOriginPatterns("*");
    }
}