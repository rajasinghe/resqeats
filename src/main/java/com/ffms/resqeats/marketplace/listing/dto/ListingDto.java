package com.ffms.resqeats.marketplace.listing.dto;

import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import com.ffms.resqeats.marketplace.restaurant.dto.RestaurantDto;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Food listing per BACKEND_SPEC.md §4.3, with the embedded {@code restaurant}
 * summary required by the browse/detail screens (§6.4). The embedded restaurant
 * is null for the owner's own-listing views (§6.5).
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ListingDto {
    private String id;
    private String restaurantId;
    private String title;
    private String description;
    private ListingCategory category;
    private String imageUrl;
    private BigDecimal originalPrice;
    private BigDecimal discountedPrice;
    private Integer quantityAvailable;
    private Instant expiresAt;
    private BigDecimal co2SavedKg;
    private ListingStatus status;
    private RestaurantDto restaurant;
}
