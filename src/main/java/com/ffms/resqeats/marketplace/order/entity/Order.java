package com.ffms.resqeats.marketplace.order.entity;

import com.ffms.resqeats.marketplace.common.MarketplaceEntity;
import com.ffms.resqeats.marketplace.order.enums.OrderStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Order per BACKEND_SPEC.md §4.4. Every order belongs to exactly one restaurant.
 * Items and status history are snapshotted/append-only.
 */
@Entity(name = "MktOrder")
@Table(name = "mkt_order", indexes = {
        @Index(name = "idx_order_customer", columnList = "customer_id"),
        @Index(name = "idx_order_restaurant", columnList = "restaurant_id"),
        @Index(name = "idx_order_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Order extends MarketplaceEntity {

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    /** Denormalized snapshot at order time. */
    @Column(name = "customer_name", nullable = false, length = 200)
    private String customerName;

    @Column(name = "restaurant_id", nullable = false)
    private Long restaurantId;

    /** Denormalized snapshot at order time. */
    @Column(name = "restaurant_name", nullable = false, length = 200)
    private String restaurantName;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mkt_order_item", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_index")
    @Builder.Default
    private List<OrderItem> items = new ArrayList<>();

    /** Server-computed sum of unitPrice * quantity. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private OrderStatus status = OrderStatus.pending;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mkt_order_status_event", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "event_index")
    @Builder.Default
    private List<OrderStatusEvent> statusHistory = new ArrayList<>();

    /** Human label chosen at checkout, e.g. "ASAP (15-20 min)". */
    @Column(name = "pickup_time", length = 100)
    private String pickupTime;

    /**
     * Apply a status transition: set the status and append the matching timeline event.
     * Callers must have validated the transition via {@link OrderStatus#canTransitionTo}.
     */
    public void transitionTo(OrderStatus next, Instant at) {
        this.status = next;
        this.statusHistory.add(OrderStatusEvent.builder().status(next).at(at).build());
    }
}
