package com.ffms.resqeats.marketplace.auth.dto;

import com.ffms.resqeats.marketplace.user.dto.PublicUserDto;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * Response for GET /auth/me (§6.1): {@code { "user": { ... } }}.
 */
@Data
@AllArgsConstructor
public class MeResponse {
    private PublicUserDto user;
}
