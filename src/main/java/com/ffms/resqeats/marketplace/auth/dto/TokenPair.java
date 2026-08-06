package com.ffms.resqeats.marketplace.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Rotated token pair returned by POST /auth/refresh (§6.1).
 */
@Data
@AllArgsConstructor
public class TokenPair {
    private String accessToken;
    private String refreshToken;
}
