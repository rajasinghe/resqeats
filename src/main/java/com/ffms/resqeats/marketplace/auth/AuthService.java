package com.ffms.resqeats.marketplace.auth;

import com.ffms.resqeats.auth.entity.RefreshToken;
import com.ffms.resqeats.auth.service.RefreshTokenService;
import com.ffms.resqeats.exception.security.RefreshTokenException;
import com.ffms.resqeats.jwt.JwtUtils;
import com.ffms.resqeats.marketplace.location.LocationService;
import com.ffms.resqeats.marketplace.auth.dto.AuthResponse;
import com.ffms.resqeats.marketplace.auth.dto.LoginRequest;
import com.ffms.resqeats.marketplace.auth.dto.RegisterRequest;
import com.ffms.resqeats.marketplace.auth.dto.TokenPair;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
import com.ffms.resqeats.marketplace.user.SpecRole;
import com.ffms.resqeats.marketplace.user.UserMapper;
import com.ffms.resqeats.marketplace.web.ApiException;
import com.ffms.resqeats.marketplace.web.dto.ErrorEnvelope.FieldDetail;
import com.ffms.resqeats.security.CustomUserDetails;
import com.ffms.resqeats.user.entity.User;
import com.ffms.resqeats.user.enums.UserRole;
import com.ffms.resqeats.user.enums.UserStatus;
import com.ffms.resqeats.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Authentication service for the spec API surface (BACKEND_SPEC.md §6.1).
 * Reuses the existing JWT + refresh-token infrastructure while exposing the
 * spec's register/login/refresh/logout/me contract with the two-role model.
 */
@Service("marketplaceAuthService")
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final RefreshTokenService refreshTokenService;
    private final UserMapper userMapper;
    private final LocationService locationService;

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String role = req.getRole() == null ? null : req.getRole().trim().toLowerCase();
        if (!SpecRole.isValid(role)) {
            throw ApiException.validation("Invalid role.",
                    List.of(FieldDetail.builder().field("role").issue("must be 'customer' or 'owner'").build()));
        }

        String email = normalizeEmail(req.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw ApiException.emailTaken();
        }

        boolean isOwner = SpecRole.OWNER.equals(role);
        if (isOwner) {
            validateRestaurant(req.getRestaurant());
        }

        // Owners must pick a location; for a customer it is just a default for the
        // browse filter, so it stays optional.
        Long restaurantCityId = isOwner
                ? locationService.requireCity(req.getRestaurant().getCityId(),
                        req.getRestaurant().getDistrictId(), "restaurant.cityId")
                : null;
        Long customerCityId = (!isOwner && req.getDefaultCityId() != null)
                ? locationService.requireCity(req.getDefaultCityId(), null, "cityId")
                : null;

        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(req.getPassword()))
                .role(SpecRole.toUserRole(role))
                .name(req.getName())
                .cityId(customerCityId)
                .districtId(req.getDefaultCityId())
                .status(UserStatus.ACTIVE)
                .build();
        user = userRepository.save(user);

        if (isOwner) {
            RegisterRequest.RestaurantInfo info = req.getRestaurant();
            Restaurant restaurant = Restaurant.builder()
                    .ownerId(user.getId())
                    .name(info.getName())
                    // No category is asked for at signup: it is implied by the
                    // listings the owner goes on to create.
                    .address(info.getAddress())
                    .cityId(restaurantCityId)
                    .rating(BigDecimal.ZERO)
                    .description("")
                    .build();
            restaurantRepository.save(restaurant);
        }

        return buildAuthResponse(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest req) {
        String email = normalizeEmail(req.getEmail());
        User user = userRepository.findByEmail(email)
                .orElseThrow(ApiException::invalidCredentials);

        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw ApiException.invalidCredentials();
        }
        return buildAuthResponse(user);
    }

    @Transactional
    public TokenPair refresh(String refreshToken) {
        RefreshToken current;
        try {
            current = refreshTokenService.verifyRefreshToken(refreshToken);
        } catch (RefreshTokenException ex) {
            throw ApiException.invalidRefreshToken();
        }

        User user = userRepository.findById(current.getUserId())
                .orElseThrow(ApiException::invalidRefreshToken);

        // Rotate: revoke the presented token and mint a fresh pair.
        refreshTokenService.revokeRefreshToken(refreshToken);
        String newRefresh = refreshTokenService.createRefreshTokenForUser(user.getId()).getToken();
        String access = generateAccessToken(user);
        return new TokenPair(access, newRefresh);
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        try {
            refreshTokenService.revokeRefreshToken(refreshToken);
        } catch (RefreshTokenException ignored) {
            // Idempotent logout: unknown/already-revoked token is a no-op.
        }
    }

    @Transactional(readOnly = true)
    public User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(ApiException::unauthenticated);
    }

    // ---- helpers ----

    private void validateRestaurant(RegisterRequest.RestaurantInfo info) {
        List<FieldDetail> missing = new ArrayList<>();
        if (info == null || isBlank(info.getName())) {
            missing.add(FieldDetail.builder().field("restaurant.name").issue("required").build());
        }
        // restaurant.category is optional (BACKEND_ADDITIONS §3) — defaulted server-side.
        if (info == null || isBlank(info.getAddress())) {
            missing.add(FieldDetail.builder().field("restaurant.address").issue("required").build());
        }
        // Collected here rather than left to requireCity so a signup missing several
        // fields reports them all at once instead of one per round-trip.
        if (info == null || info.getCityId() == null) {
            missing.add(FieldDetail.builder().field("restaurant.cityId").issue("required").build());
        }
        log.debug("sadasda:"+missing.toString());
        if (!missing.isEmpty()) {
            throw ApiException.validation("Restaurant details are required for owner accounts.", missing);
        }
    }

    private AuthResponse buildAuthResponse(User user) {
        String access = generateAccessToken(user);
        String refresh = refreshTokenService.createRefreshTokenForUser(user.getId()).getToken();
        return AuthResponse.builder()
                .user(userMapper.toPublicUser(user))
                .accessToken(access)
                .refreshToken(refresh)
                .build();
    }

    private String generateAccessToken(User user) {
        return jwtUtils.generateToken(CustomUserDetails.build(user));
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase();
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
