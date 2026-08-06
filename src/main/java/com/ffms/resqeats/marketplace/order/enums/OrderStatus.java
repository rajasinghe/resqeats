package com.ffms.resqeats.marketplace.order.enums;

import java.util.Set;

/**
 * Order status per BACKEND_SPEC.md §4.7 / §8 state machine.
 *
 * <p>Constants are lowercase so Jackson serializes them verbatim to match the
 * frontend contract. Transitions are owner-driven (and one customer action);
 * there is NO auto-advancer.</p>
 *
 * <pre>
 *   pending ──▶ accepted ──▶ preparing ──▶ ready ──▶ completed  (terminal)
 *      │  └────▶ rejected  (terminal)
 *      └───────▶ cancelled (terminal)
 * </pre>
 */
public enum OrderStatus {
    pending,
    accepted,
    rejected,
    preparing,
    ready,
    completed,
    cancelled;

    /**
     * Whether a transition from this status to {@code target} is permitted.
     * Enforced server-side; any violation → 409 ILLEGAL_TRANSITION.
     */
    public boolean canTransitionTo(OrderStatus target) {
        return switch (this) {
            case pending -> target == accepted || target == rejected || target == cancelled;
            case accepted -> target == preparing;
            case preparing -> target == ready;
            case ready -> target == completed;
            case rejected, completed, cancelled -> false; // terminal
        };
    }

    public boolean isTerminal() {
        return this == rejected || this == completed || this == cancelled;
    }

    /**
     * Statuses that count toward revenue/impact in sales reports (§6.8):
     * everything the owner has committed to (not pending/rejected/cancelled).
     */
    public static final Set<OrderStatus> REVENUE_STATUSES =
            Set.of(accepted, preparing, ready, completed);
}
