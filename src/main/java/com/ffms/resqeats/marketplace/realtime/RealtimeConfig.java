package com.ffms.resqeats.marketplace.realtime;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.HttpRequestHandler;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import org.springframework.web.socket.server.support.WebSocketHttpRequestHandler;

import java.util.Map;

/**
 * Registers the raw {@code /realtime} WebSocket endpoint (BACKEND_SPEC.md §7.1) at
 * the low level, deliberately WITHOUT {@code @EnableWebSocket}: the legacy STOMP
 * config already uses {@code @EnableWebSocketMessageBroker}, and enabling both would
 * duplicate the {@code webSocketHandlerMapping} bean and fail startup.
 *
 * <p>Token auth is enforced inside {@link RealtimeWebSocketHandler}. With
 * {@code server.servlet.context-path=/api/v1} the effective URL is {@code /api/v1/realtime}.</p>
 */
@Configuration
public class RealtimeConfig {

    @Bean
    public WebSocketHttpRequestHandler realtimeHttpRequestHandler(RealtimeWebSocketHandler handler) {
        return new WebSocketHttpRequestHandler(handler);
    }

    @Bean
    public SimpleUrlHandlerMapping realtimeHandlerMapping(WebSocketHttpRequestHandler realtimeHttpRequestHandler) {
        SimpleUrlHandlerMapping mapping = new SimpleUrlHandlerMapping();
        mapping.setOrder(Ordered.HIGHEST_PRECEDENCE);
        mapping.setUrlMap(Map.<String, HttpRequestHandler>of("/realtime", realtimeHttpRequestHandler));
        return mapping;
    }
}
