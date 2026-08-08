package com.ffms.resqeats.config;

import com.ffms.resqeats.common.logging.CachedBodyHttpServletRequest;
import com.ffms.resqeats.common.logging.PayloadFormatter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ansi.AnsiColor;
import org.springframework.boot.ansi.AnsiOutput;
import org.springframework.boot.ansi.AnsiStyle;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Logs each request as a single readable block: method, path, status, duration
 * and — for JSON — the pretty printed, redacted request body.
 *
 * <p>Runs ahead of the Spring Security chain so requests rejected during
 * authentication still produce a log line with their payload, which is usually
 * when you most want to see it.</p>
 *
 * <p>The whole request is emitted in one logging call so concurrent requests
 * cannot interleave their lines.</p>
 *
 * <p>Correlation IDs are owned by {@code CorrelationIdFilter}; this filter only
 * reads what is already in the MDC.</p>
 */
@Component
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    /** Methods that never carry a body worth reading. */
    private static final Set<String> BODYLESS = Set.of("GET", "HEAD", "DELETE", "OPTIONS", "TRACE");

    private static final Set<String> SENSITIVE_HEADERS = Set.of("authorization", "cookie", "set-cookie");

    @Value("${app.logging.request.enabled:true}")
    private boolean enabled;

    @Value("${app.logging.request.log-headers:false}")
    private boolean logHeaders;

    @Value("${app.logging.request.log-payload:true}")
    private boolean logPayload;

    @Value("${app.logging.request.max-payload-bytes:10000}")
    private int maxPayloadBytes;

    @Value("${app.logging.request.exclude-patterns:}")
    private String excludePatterns;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
        if (!enabled) return true;
        if (excludePatterns == null || excludePatterns.isBlank()) return false;
        List<String> patterns = Arrays.stream(excludePatterns.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        String path = request.getRequestURI();
        for (String p : patterns) {
            if (PATH_MATCHER.match(p, path)) return true;
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        HttpServletRequest effectiveRequest = request;
        byte[] body = null;

        if (shouldCaptureBody(request)) {
            CachedBodyHttpServletRequest cached = new CachedBodyHttpServletRequest(request);
            effectiveRequest = cached;
            body = cached.getBody();
        }

        long start = System.nanoTime();
        try {
            filterChain.doFilter(effectiveRequest, response);
        } finally {
            long millis = (System.nanoTime() - start) / 1_000_000;
            log.info("{}", render(request, response, body, millis));
        }
    }

    /**
     * Capture the body only when it is small, textual and actually present.
     * Multipart uploads are skipped so file bytes are never buffered or dumped.
     */
    private boolean shouldCaptureBody(HttpServletRequest request) {
        if (!logPayload) return false;
        if (BODYLESS.contains(request.getMethod())) return false;

        String contentType = request.getContentType();
        if (contentType != null && contentType.toLowerCase().startsWith("multipart/")) return false;

        int length = request.getContentLength();
        return length != 0 && length <= maxPayloadBytes;
    }

    private String render(HttpServletRequest request, HttpServletResponse response, byte[] body, long millis) {
        String method = request.getMethod();
        String uri = request.getRequestURI();
        // Tokens travel in the query string on the WebSocket handshake.
        String query = PayloadFormatter.redactQuery(request.getQueryString());
        int status = response.getStatus();

        StringBuilder out = new StringBuilder(256);
        out.append(AnsiOutput.toString(methodColor(method), AnsiStyle.BOLD, method, AnsiStyle.NORMAL, AnsiColor.DEFAULT))
                .append(' ')
                .append(uri)
                .append(query != null ? "?" + query : "")
                .append(AnsiOutput.toString(AnsiStyle.FAINT, " → ", AnsiStyle.NORMAL))
                .append(AnsiOutput.toString(statusColor(status), String.valueOf(status), AnsiColor.DEFAULT))
                .append(AnsiOutput.toString(AnsiStyle.FAINT,
                        " " + millis + "ms  " + request.getRemoteAddr(), AnsiStyle.NORMAL));

        if (logHeaders) {
            appendHeaders(out, request);
        }

        String payload = PayloadFormatter.format(body, request.getContentType(), maxPayloadBytes);
        if (payload != null) {
            out.append('\n').append(indent(payload));
        }

        return out.toString();
    }

    private void appendHeaders(StringBuilder out, HttpServletRequest request) {
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            if (SENSITIVE_HEADERS.contains(name.toLowerCase())) continue;
            String joined = Collections.list(request.getHeaders(name)).stream().collect(Collectors.joining(","));
            out.append('\n').append(AnsiOutput.toString(AnsiStyle.FAINT, "  " + name + ": " + joined, AnsiStyle.NORMAL));
        }
    }

    /** Indent a block so it reads as part of the request line above it. */
    private String indent(String block) {
        return block.lines().map(line -> "  " + line).collect(Collectors.joining("\n"));
    }

    private AnsiColor methodColor(String method) {
        return switch (method) {
            case "GET" -> AnsiColor.BRIGHT_GREEN;
            case "POST" -> AnsiColor.BRIGHT_BLUE;
            case "PUT", "PATCH" -> AnsiColor.BRIGHT_YELLOW;
            case "DELETE" -> AnsiColor.BRIGHT_RED;
            default -> AnsiColor.DEFAULT;
        };
    }

    private AnsiColor statusColor(int status) {
        if (status >= 500) return AnsiColor.BRIGHT_RED;
        if (status >= 400) return AnsiColor.BRIGHT_YELLOW;
        if (status >= 300) return AnsiColor.BRIGHT_CYAN;
        return AnsiColor.BRIGHT_GREEN;
    }
}
