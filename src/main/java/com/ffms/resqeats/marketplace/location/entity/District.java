package com.ffms.resqeats.marketplace.location.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One of Sri Lanka's 25 administrative districts.
 *
 * <p>Static reference data, seeded once by {@code LocationSeeder}. Deliberately
 * not a {@code MarketplaceEntity}: created/updated timestamps mean nothing for a
 * fixed list of districts.</p>
 */
@Entity
@Table(name = "mkt_district")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class District {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100, unique = true)
    private String name;
}
