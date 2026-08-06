package com.ffms.resqeats.marketplace.auth.dto;

import com.ffms.resqeats.marketplace.user.dto.PublicUserDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

/**
 * Response for register/login per BACKEND_SPEC.md §6.1.
 */
@Data
@Builder
@AllArgsConstructor
public class AuthResponse {
    private PublicUserDto user;
    private String accessToken;
    private String refreshToken;
}
