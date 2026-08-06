package com.ffms.resqeats.marketplace.listing.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Partial update payload per BACKEND_SPEC.md §6.5. Any field may be present;
 * {@code status} supports the archive/unarchive toggle ("archived" | "active").
 * All fields nullable — only non-null fields are applied.
 */
@Data
public class UpdateListingRequest {
    private String title;
    private String description;
    private String category;
    private String imageUrl;
    private BigDecimal originalPrice;
    private BigDecimal discountedPrice;
    private Integer quantityAvailable;
    private Instant expiresAt;
    private BigDecimal co2SavedKg;
    private String status;
}
