package com.ffms.resqeats.jwt;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Authentication entry point emitting the spec error envelope (BACKEND_SPEC.md §3.6):
 * {@code { "error": { "code": "UNAUTHENTICATED", "message": ... } }}.
 */
@Slf4j
@Component
public class AuthEntryPointJwt implements AuthenticationEntryPoint {

    /** Jackson 3 mappers are immutable, so this is built once and shared. */
    private static final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        int status;
        String code;
        String message;

        if (authException instanceof AccountStatusException) {
            status = HttpServletResponse.SC_FORBIDDEN;
            code = "FORBIDDEN";
            message = "Your account is disabled or locked.";
        } else if (authException instanceof InternalAuthenticationServiceException) {
            status = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            code = "INTERNAL_ERROR";
            message = "An unexpected error occurred. Please try again later.";
            log.error("Internal authentication error", authException);
        } else {
            status = HttpServletResponse.SC_UNAUTHORIZED;
            code = "UNAUTHENTICATED";
            message = "Authentication is required.";
        }

        writeError(response, status, code, message);
    }

    static void writeError(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setStatus(status);

        Map<String, Object> body = Map.of("error", errorBody(code, message));
        objectMapper.writeValue(response.getOutputStream(), body);
    }

    private static Map<String, Object> errorBody(String code, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);
        return error;
    }
}
