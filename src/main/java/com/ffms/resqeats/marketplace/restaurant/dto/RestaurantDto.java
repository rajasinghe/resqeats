package com.ffms.resqeats.marketplace.restaurant.dto;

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
    private String name;
    private String category;
    private String address;
    private String imageUrl;
    private BigDecimal rating;
    private String description;
}
