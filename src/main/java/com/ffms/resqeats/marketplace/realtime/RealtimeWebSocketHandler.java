package com.ffms.resqeats.marketplace.realtime;

import com.ffms.resqeats.jwt.JwtUtils;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
import com.ffms.resqeats.user.enums.UserRole;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Handler for the {@code /realtime} namespace (BACKEND_SPEC.md §7). Validates the
 * JWT on connect (token via {@code ?token=} query param or {@code Authorization}
 * header, §7.2), auto-joins the identity-derived rooms, and never accepts
 * client→server mutations (§7.4).
 *
 * <p>Registered at the low level (see {@link RealtimeConfig}) rather than via
 * {@code @EnableWebSocket}, to avoid clashing with the legacy STOMP broker.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RealtimeWebSocketHandler extends TextWebSocketHandler {

    private final RealtimeService realtimeService;
    private final JwtUtils jwtUtils;
    private final RestaurantRepository restaurantRepository;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = extractToken(session);
        if (token == null || !safeValidate(token)) {
            close(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        Claims claims;
        Long userId;
        try {
            claims = jwtUtils.getClaims(token);
            userId = Long.valueOf(claims.getSubject());
        } catch (Exception e) {
            close(session, CloseStatus.POLICY_VIOLATION);
            return;
        }

        realtimeService.join(Rooms.user(userId), session);

        String role = claims.get("role", String.class);
        if (role != null && UserRole.MERCHANT_USER.name().equals(role)) {
            restaurantRepository.findByOwnerId(userId)
                    .map(Restaurant::getId)
                    .ifPresent(rid -> realtimeService.join(Rooms.restaurant(rid), session));
        }
        log.debug("Realtime connected: user={}", userId);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        // No client→server events are supported (§7.4). Ignore inbound frames.
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        realtimeService.leaveAll(session);
    }

    private boolean safeValidate(String token) {
        try {
            return jwtUtils.validateJwtToken(token);
        } catch (Exception e) {
            return false;
        }
    }

    private String extractToken(WebSocketSession session) {
        URI uri = session.getUri();
        if (uri != null) {
            List<String> tokens = UriComponentsBuilder.fromUri(uri).build().getQueryParams().get("token");
            if (tokens != null && !tokens.isEmpty()) {
                return tokens.get(0);
            }
        }
        List<String> auth = session.getHandshakeHeaders().get("Authorization");
        if (auth != null && !auth.isEmpty() && auth.get(0).startsWith("Bearer ")) {
            return auth.get(0).substring(7);
        }
        return null;
    }

    private void close(WebSocketSession session, CloseStatus status) {
        try {
            session.close(status);
        } catch (Exception ignored) {
            // best effort
        }
    }
}
