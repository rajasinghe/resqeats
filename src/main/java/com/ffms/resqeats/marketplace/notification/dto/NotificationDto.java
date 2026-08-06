package com.ffms.resqeats.marketplace.notification.dto;

import com.ffms.resqeats.marketplace.notification.enums.NotificationType;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * Notification per BACKEND_SPEC.md §4.8 / §7.3.
 */
@Data
@Builder
@JsonInclude(JsonInclude.Include.ALWAYS)
public class NotificationDto {
    private String id;
    private String userId;
    private NotificationType type;
    private String title;
    private String message;
    private String orderId;
    private boolean read;
    private Instant createdAt;
}
