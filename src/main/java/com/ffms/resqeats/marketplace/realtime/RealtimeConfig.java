package com.ffms.resqeats.marketplace.realtime;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.HttpRequestHandler;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import org.springframework.web.socket.server.support.WebSocketHttpRequestHandler;

import java.util.Map;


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
