package com.ffms.resqeats.marketplace.listing.entity;

import com.ffms.resqeats.marketplace.common.MarketplaceEntity;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Food listing per BACKEND_SPEC.md §4.3.
 *
 * <p>Server rules: when {@code quantityAvailable} reaches 0, {@code status} becomes
 * {@code sold_out}; {@code archived} listings are hidden from customer browse but retained.</p>
 */
@Entity
@Table(name = "mkt_food_listing", indexes = {
        @Index(name = "idx_listing_restaurant", columnList = "restaurant_id"),
        @Index(name = "idx_listing_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FoodListing extends MarketplaceEntity {

    @Column(name = "restaurant_id", nullable = false)
    private Long restaurantId;

    /** Read-only association (backed by restaurant_id) for search joins. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "restaurant_id", insertable = false, updatable = false)
    private Restaurant restaurant;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ListingCategory category;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    /** Pre-discount price; must be > discountedPrice. */
    @Column(name = "original_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal originalPrice;

    /** Rescue price; >= 0. */
    @Column(name = "discounted_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal discountedPrice;

    @Column(name = "quantity_available", nullable = false)
    private Integer quantityAvailable;

    /** Pickup/rescue deadline. */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Impact metric per unit (kg CO2 saved). */
    @Column(name = "co2_saved_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal co2SavedKg;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private ListingStatus status = ListingStatus.active;

    /** Recompute {@link #status} from stock (sold_out at 0), unless archived. */
    public void syncStatusWithStock() {
        if (status == ListingStatus.archived) {
            return;
        }
        this.status = (quantityAvailable != null && quantityAvailable <= 0)
                ? ListingStatus.sold_out
                : ListingStatus.active;
    }
}
