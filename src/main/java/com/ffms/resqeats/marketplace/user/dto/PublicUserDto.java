package com.ffms.resqeats.marketplace.user.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * Public user object per BACKEND_SPEC.md §4.1 — never includes the password hash.
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.ALWAYS)
public class PublicUserDto {
    private String id;
    private String name;
    private String email;
    /** "customer" | "owner". */
    private String role;
    private String avatarUrl;
    /** Present only for owners; null otherwise. */
    private String restaurantId;
    private Instant createdAt;
}
