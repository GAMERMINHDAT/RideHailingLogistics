package com.ridehailing.ridehailinglogistics.websocket;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SessionRegistry {

    // driverId -> session
    private final Map<Long, WebSocketSession> driverSessions = new ConcurrentHashMap<>();

    // driverId -> danh sách customer đang theo dõi tài xế đó
    private final Map<Long, Set<WebSocketSession>> trackingSessions = new ConcurrentHashMap<>();

    public void registerDriver(Long driverId, WebSocketSession session) {
        driverSessions.put(driverId, session);
    }

    public void removeDriver(Long driverId) {
        driverSessions.remove(driverId);
    }

    public WebSocketSession getDriverSession(Long driverId) {
        return driverSessions.get(driverId);
    }

    public boolean sendToDriver(Long driverId, String payload) {
        WebSocketSession session = driverSessions.get(driverId);
        if (session == null || !session.isOpen()) return false;
        try {
            synchronized (session) {
                session.sendMessage(new TextMessage(payload));
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public void addTracker(Long driverId, WebSocketSession session) {
        trackingSessions.computeIfAbsent(driverId, k -> ConcurrentHashMap.newKeySet()).add(session);
    }

    public void removeTracker(Long driverId, WebSocketSession session) {
        Set<WebSocketSession> set = trackingSessions.get(driverId);
        if (set != null) set.remove(session);
    }

    public Set<WebSocketSession> getTrackers(Long driverId) {
        return trackingSessions.getOrDefault(driverId, Collections.emptySet());
    }

    public void sendToTrackers(Long driverId, String payload) {
        for (WebSocketSession tracker : getTrackers(driverId)) {
            if (tracker.isOpen()) {
                try {
                    synchronized (tracker) {
                        tracker.sendMessage(new TextMessage(payload));
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }
}
