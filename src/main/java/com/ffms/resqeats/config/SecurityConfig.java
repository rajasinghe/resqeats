package com.ffms.resqeats.config;

import com.ffms.resqeats.jwt.AuthEntryPointJwt;
import com.ffms.resqeats.jwt.AuthTokenFilter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Security configuration.
 *
 * <p>Two roles, no hierarchy: {@code CUSTOMER_USER} and {@code MERCHANT_USER}
 * (see {@link com.ffms.resqeats.user.enums.UserRole}).</p>
 *
 * <p>The rules below decide only whether a request is public or authenticated.
 * <em>Which</em> of the two roles may reach an endpoint is declared at the
 * controller with {@code @CustomerOnly} / {@code @OwnerOnly}, so the role
 * policy sits next to the handler it protects instead of in a URL table that
 * drifts away from it.</p>
 *
 * <p>Row ownership ("is this <em>your</em> restaurant?") is not handled here —
 * the owner services scope every query by {@code Restaurant.ownerId}.</p>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /** Unauthenticated endpoints. */
    private static final String[] PUBLIC_POST = {
            "/auth/register", "/auth/login", "/auth/refresh", "/auth/logout"
    };

    private static final String[] SWAGGER = {
            "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/v3/api-docs.yaml"
    };

    @Autowired
    private AuthEntryPointJwt unauthorizedHandler;

    @Autowired
    private Environment environment;

    @Bean
    public AuthTokenFilter authenticationJwtTokenFilter() {
        return new AuthTokenFilter();
    }

    /** Used by AuthService to hash and verify passwords. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        // Local SPA dev servers (Vite/CRA/etc). Add production origins via gateway/proxy as needed.
        config.setAllowedOrigins(List.of("http://localhost:5173", "http://localhost:3000"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With", "Origin", "Accept"));
        config.setExposedHeaders(List.of("Authorization"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        boolean isProduction = Arrays.asList(environment.getActiveProfiles()).contains("prod");

        // CSRF disabled is correct for a stateless bearer-token API.
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .exceptionHandling(exception -> exception.authenticationEntryPoint(unauthorizedHandler))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.POST, PUBLIC_POST).permitAll();
                    // Uploaded images are publicly fetchable; POST /uploads stays authenticated.
                    auth.requestMatchers(HttpMethod.GET, "/uploads/**").permitAll();
                    // The signup form needs the district/city picker before any token exists.
                    auth.requestMatchers(HttpMethod.GET, "/locations").permitAll();
                    auth.requestMatchers("/ws/**", "/ws-native/**", "/realtime/**").permitAll();
                    auth.requestMatchers("/actuator/health").permitAll();

                    // API docs are unavailable in production.
                    if (isProduction) {
                        auth.requestMatchers(SWAGGER).denyAll();
                    } else {
                        auth.requestMatchers(SWAGGER).permitAll();
                    }

                    // Everything else needs a valid token; the role check is on the controller.
                    auth.anyRequest().authenticated();
                });

        http.addFilterBefore(authenticationJwtTokenFilter(), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
