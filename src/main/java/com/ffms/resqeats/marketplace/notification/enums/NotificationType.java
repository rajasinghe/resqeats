package com.ffms.resqeats.marketplace.notification.enums;

/**
 * Notification type per BACKEND_SPEC.md §4.8.
 *
 * <p>Lowercase constants serialize verbatim ("order_update" / "new_order").</p>
 * <ul>
 *   <li>{@code new_order} → sent to the owner when a customer places an order.</li>
 *   <li>{@code order_update} → sent to the customer when their order status changes.</li>
 * </ul>
 */
public enum NotificationType {
    order_update,
    new_order
}
