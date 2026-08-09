package com.ffms.resqeats.jwt;

import com.ffms.resqeats.security.CustomUserDetailsService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * JWT authentication filter — the single entry point for turning a bearer
 * token into an authenticated principal.
 *
 * <p>Per request it validates the token, loads the user, and puts a
 * {@link com.ffms.resqeats.security.CustomUserDetails} principal into Spring's
 * {@link SecurityContextHolder}. Authorization is then decided downstream by
 * {@code @CustomerOnly} / {@code @OwnerOnly} on the controllers.</p>
 *
 * <p>The 401 handling covers token processing ONLY. The downstream chain runs
 * outside that catch so controller and service exceptions keep their real
 * status instead of being reported as UNAUTHENTICATED.</p>
 */
@Slf4j
public class AuthTokenFilter extends OncePerRequestFilter {

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private CustomUserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        try {
            try {
                authenticate(request);
            } catch (Exception e) {
                // The correlation ID is already on every line via the MDC —
                // CorrelationIdFilter owns it for the whole request.
                log.error("Authentication error: {}", e.getMessage(), e);

                // Clear any partially set context
                SecurityContextHolder.clearContext();

                // Spec error envelope (BACKEND_SPEC.md §3.6).
                AuthEntryPointJwt.writeError(response, HttpServletResponse.SC_UNAUTHORIZED,
                        "UNAUTHENTICATED", "Authentication failed. Please log in again.");
                return; // stop the chain — do not run downstream filters
            }

            // Outside the catch above: downstream exceptions must keep their own
            // status and reach the @RestControllerAdvice handlers.
            filterChain.doFilter(request, response);

        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /**
     * Authenticate the request from its bearer token. A request with no token
     * is left unauthenticated — the filter chain decides whether that is
     * allowed for the target endpoint.
     */
    private void authenticate(HttpServletRequest request) {
        String jwt = parseJwt(request);
        if (jwt == null) {
            return;
        }

        try {
            if (!jwtUtils.validateJwtToken(jwt)) {
                return;
            }
        } catch (Exception e) {
            // An expired or malformed token is treated as no token at all, not as
            // an error. Rejecting here would 401 the *public* endpoints too, so a
            // user whose access token lapsed could not load the signup form's
            // location picker. Protected endpoints still 401 — the request simply
            // stays unauthenticated and AuthEntryPointJwt handles it.
            log.debug("Ignoring unusable bearer token: {}", e.getMessage());
            return;
        }

        String userId = jwtUtils.getUserIdFromJwtToken(jwt);
        UserDetails userDetails = userDetailsService.loadUserByUsername(userId);

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        userDetails,
                        null,
                        userDetails.getAuthorities());
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

        SecurityContextHolder.getContext().setAuthentication(authentication);

        log.debug("Authenticated user: {}, authorities: {}", userId, userDetails.getAuthorities());
    }

    /**
     * Parse JWT from Authorization header.
     */
    private String parseJwt(HttpServletRequest request) {
        String headerAuth = request.getHeader("Authorization");
        if (StringUtils.hasText(headerAuth) && headerAuth.startsWith("Bearer ")) {
            return headerAuth.substring(7);
        }
        return null;
    }
}
