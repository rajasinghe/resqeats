package com.ffms.resqeats.marketplace.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory room registry and broadcaster for the {@code /realtime} namespace
 * (BACKEND_SPEC.md §7). Emits {@code { "event": ..., "data": ... }} JSON frames.
 *
 * <p>Events are at-least-once, best-effort hints (§7.5); clients reconcile via REST
 * on (re)connect, so a failed send is logged and ignored. For horizontal scaling
 * this in-memory registry would be fronted by a shared pub/sub (§7.5) — out of scope for v1.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RealtimeService {

    private final ObjectMapper objectMapper;

    /** room name → live sessions. */
    private final Map<String, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();

    void join(String room, WebSocketSession session) {
        rooms.computeIfAbsent(room, r -> ConcurrentHashMap.newKeySet()).add(session);
    }

    void leaveAll(WebSocketSession session) {
        rooms.values().forEach(set -> set.remove(session));
    }

    public void toUser(Long userId, String event, Object data) {
        broadcast(Rooms.user(userId), event, data);
    }

    public void toRestaurant(Long restaurantId, String event, Object data) {
        broadcast(Rooms.restaurant(restaurantId), event, data);
    }

    @Async
    public void broadcast(String room, String event, Object data) {
        Set<WebSocketSession> sessions = rooms.get(room);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        String frame;
        try {
            Map<String, Object> envelope = new LinkedHashMap<>();
            envelope.put("event", event);
            envelope.put("data", data);
            frame = objectMapper.writeValueAsString(envelope);
        } catch (Exception e) {
            log.error("Failed to serialize realtime frame for event {}", event, e);
            return;
        }
        TextMessage message = new TextMessage(frame);
        for (WebSocketSession session : sessions) {
            sendQuietly(session, message);
        }
    }

    private void sendQuietly(WebSocketSession session, TextMessage message) {
        if (!session.isOpen()) {
            leaveAll(session);
            return;
        }
        try {
            synchronized (session) {
                session.sendMessage(message);
            }
        } catch (IOException e) {
            log.debug("Realtime send failed; dropping session {}", session.getId());
            try {
                session.close(CloseStatus.SERVER_ERROR);
            } catch (IOException ignored) {
                // best effort
            }
            leaveAll(session);
        }
    }
}
