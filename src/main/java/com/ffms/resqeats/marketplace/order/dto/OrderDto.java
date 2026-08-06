package com.ffms.resqeats.marketplace.order.dto;

import com.ffms.resqeats.marketplace.order.enums.OrderStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Order per BACKEND_SPEC.md §4.4 (also the full payload of order:new / order:updated).
 */
@Data
@Builder
public class OrderDto {
    private String id;
    private String customerId;
    private String customerName;
    private String restaurantId;
    private String restaurantName;
    private List<OrderItemDto> items;
    private BigDecimal total;
    private OrderStatus status;
    private List<OrderStatusEventDto> statusHistory;
    private String pickupTime;
    private Instant createdAt;
}
