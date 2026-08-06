package com.ffms.resqeats.marketplace.listing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Create-listing payload per BACKEND_SPEC.md §6.5. Semantic price/expiry checks
 * (INVALID_PRICE etc.) happen in the service.
 */
@Data
public class CreateListingRequest {

    @NotBlank(message = "required")
    private String title;

    @NotBlank(message = "required")
    private String description;

    @NotBlank(message = "required")
    private String category;

    private String imageUrl;

    @NotNull(message = "required")
    @PositiveOrZero(message = "must be >= 0")
    private BigDecimal originalPrice;

    @NotNull(message = "required")
    @PositiveOrZero(message = "must be >= 0")
    private BigDecimal discountedPrice;

    @NotNull(message = "required")
    @PositiveOrZero(message = "must be >= 0")
    private Integer quantityAvailable;

    @NotNull(message = "required")
    private Instant expiresAt;

    @NotNull(message = "required")
    @PositiveOrZero(message = "must be >= 0")
    private BigDecimal co2SavedKg;
}
