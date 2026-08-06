package com.ffms.resqeats.marketplace.common;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.io.Serializable;
import java.time.Instant;

/**
 * Lightweight base for the spec ("marketplace") domain entities.
 *
 * <p>Deliberately independent of the legacy {@code common.model.BaseEntity}/Envers auditing:
 * the spec (BACKEND_SPEC.md) only requires {@code createdAt}/{@code updatedAt}. IDs remain
 * {@code Long} internally but are serialized as opaque strings in DTOs, per the spec's rule
 * that the frontend treats all IDs as strings and never parses them.</p>
 */
@MappedSuperclass
@Getter
@Setter
public abstract class MarketplaceEntity implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
