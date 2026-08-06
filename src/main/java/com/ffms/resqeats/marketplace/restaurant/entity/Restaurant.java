package com.ffms.resqeats.marketplace.restaurant.entity;

import com.ffms.resqeats.marketplace.common.MarketplaceEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "mkt_restaurant")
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

    /** Primary cuisine/category label. */
    @Column(nullable = false, length = 100)
    private String category;

    /** Free-text address (geocoding out of scope for v1). */
    @Column(nullable = false, length = 500)
    private String address;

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
