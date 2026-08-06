package com.ffms.resqeats.marketplace.notification.entity;

import com.ffms.resqeats.marketplace.common.MarketplaceEntity;
import com.ffms.resqeats.marketplace.notification.enums.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Persisted notification per BACKEND_SPEC.md §4.8.
 * Persistence is what makes WebSocket recovery possible: a client that missed a
 * live event still sees it via GET /notifications.
 */
@Entity(name = "MktNotification")
@Table(name = "mkt_notification", indexes = {
        @Index(name = "idx_notification_user", columnList = "user_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification extends MarketplaceEntity {

    /** Recipient (FK → User). */
    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationType type;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 500)
    private String message;

    /** Deep-link target. */
    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "is_read", nullable = false)
    @Builder.Default
    private boolean read = false;
}
