package com.ffms.resqeats.marketplace.restaurant.entity;

import com.ffms.resqeats.marketplace.common.MarketplaceEntity;
import com.ffms.resqeats.marketplace.location.entity.City;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

/**
 * Restaurant per BACKEND_SPEC.md §4.2.
 * One-to-one with an owner (User with role=owner).
 */
@Entity
@Table(name = "mkt_restaurant", indexes = {
        @Index(name = "idx_restaurant_city", columnList = "city_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Restaurant extends MarketplaceEntity {

    /** FK → User (role owner). */
    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(nullable = false, length = 150)
    private String name;

    // No category column: what a restaurant sells is whatever its listings say,
    // and FoodListing.category is a constrained enum. A second, free-text copy
    // here could only ever drift out of date or disagree with it.

    /** Street line — the part a city cannot express ("214 Galle Road"). */
    @Column(nullable = false, length = 500)
    private String address;

    /**
     * FK → City. Nullable at the schema level so restaurants created before
     * locations existed still load; required for new signups by request validation.
     * The district is reached through the city, so there is nothing to keep in sync.
     */
    @Column(name = "city_id")
    private Long cityId;

    /** Read-only association (backed by city_id) for browse joins and display. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "city_id", insertable = false, updatable = false)
    private City city;

    /** Cover image URL. */
    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    /** 0–5, one decimal; aggregate (v1 may seed static). */
    @Column(precision = 2, scale = 1)
    @Builder.Default
    private BigDecimal rating = BigDecimal.ZERO;

    @Column(length = 1000)
    private String description;
}
