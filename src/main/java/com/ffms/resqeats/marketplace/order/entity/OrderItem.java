package com.ffms.resqeats.marketplace.order.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Snapshotted order line per BACKEND_SPEC.md §4.5.
 * Prices/titles are frozen at order time so historical orders stay accurate
 * even if the underlying listing is later edited or deleted.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderItem {

    /** FK → FoodListing (reference only; prices are snapshotted). */
    @Column(name = "listing_id", nullable = false)
    private Long listingId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    /** Snapshot of discountedPrice at order time. */
    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    /** Per-unit CO2 impact snapshot (used by sales reports; not part of the API item shape). */
    @Column(name = "co2_saved_kg", precision = 10, scale = 2)
    private BigDecimal co2SavedKg;
}
