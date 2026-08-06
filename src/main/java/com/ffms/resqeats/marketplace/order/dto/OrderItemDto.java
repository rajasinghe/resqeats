package com.ffms.resqeats.marketplace.order.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

/**
 * Snapshotted order line per BACKEND_SPEC.md §4.5.
 */
@Data
@Builder
public class OrderItemDto {
    private String listingId;
    private String title;
    private String imageUrl;
    private BigDecimal unitPrice;
    private Integer quantity;
}
