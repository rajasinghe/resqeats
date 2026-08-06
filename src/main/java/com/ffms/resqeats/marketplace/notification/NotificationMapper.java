package com.ffms.resqeats.marketplace.notification;

import com.ffms.resqeats.marketplace.notification.dto.NotificationDto;
import com.ffms.resqeats.marketplace.notification.entity.Notification;
import org.springframework.stereotype.Component;

@Component
public class NotificationMapper {

    public NotificationDto toDto(Notification n) {
        return NotificationDto.builder()
                .id(String.valueOf(n.getId()))
                .userId(String.valueOf(n.getUserId()))
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .orderId(n.getOrderId() != null ? String.valueOf(n.getOrderId()) : null)
                .read(n.isRead())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
