package com.ffms.resqeats.marketplace.auth;

import com.ffms.resqeats.marketplace.auth.dto.AuthResponse;
import com.ffms.resqeats.marketplace.auth.dto.LoginRequest;
import com.ffms.resqeats.marketplace.auth.dto.MeResponse;
import com.ffms.resqeats.marketplace.auth.dto.RefreshRequest;
import com.ffms.resqeats.marketplace.auth.dto.RegisterRequest;
import com.ffms.resqeats.marketplace.auth.dto.TokenPair;
import com.ffms.resqeats.marketplace.user.UserMapper;
import com.ffms.resqeats.marketplace.web.ApiException;
import com.ffms.resqeats.security.CurrentUser;
import com.ffms.resqeats.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Auth endpoints per BACKEND_SPEC.md §6.1. Replaces the legacy AuthController.
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Tag(name = "Auth (spec)", description = "Spec-compliant authentication")
public class AuthController {

    private final AuthService authService;
    private final UserMapper userMapper;

    @PostMapping("/register")
    @Operation(summary = "Register a new user (creates a Restaurant when role=owner)")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "Log in")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate tokens using a refresh token")
    public ResponseEntity<TokenPair> refresh(@Valid @RequestBody RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request.getRefreshToken()));
    }

    @PostMapping("/logout")
    @Operation(summary = "Invalidate the refresh token")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshRequest request) {
        authService.logout(request != null ? request.getRefreshToken() : null);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @Operation(summary = "Current user (session restoration)")
    public ResponseEntity<MeResponse> me(@CurrentUser CustomUserDetails currentUser) {
        if (currentUser == null) {
            throw ApiException.unauthenticated();
        }
        return ResponseEntity.ok(new MeResponse(
                userMapper.toPublicUser(authService.requireUser(currentUser.getId()))));
    }
}
