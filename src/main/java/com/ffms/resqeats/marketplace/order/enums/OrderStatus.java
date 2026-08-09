package com.ffms.resqeats.marketplace.order.enums;

import java.util.Set;


public enum OrderStatus {
    pending,
    accepted,
    rejected,
    preparing,
    ready,
    completed,
    cancelled;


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
