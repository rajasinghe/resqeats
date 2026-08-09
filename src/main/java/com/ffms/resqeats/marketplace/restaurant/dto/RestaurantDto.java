package com.ffms.resqeats.marketplace.restaurant.dto;

import com.ffms.resqeats.marketplace.location.dto.LocationDto;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

/**
 * Restaurant object per BACKEND_SPEC.md §4.2 / §6.4 (also the embedded restaurant
 * summary inside listings).
 */
@Data
@Builder
public class RestaurantDto {
    private String id;
    /** City and district, resolved. Null for restaurants created before locations existed. */
    private LocationDto location;
    private String name;
    // No category: a restaurant's categories are those of its listings.
    private String address;
    private String imageUrl;
    private BigDecimal rating;
    private String description;
}
