package com.ffms.resqeats.marketplace.order.dto;

import com.ffms.resqeats.marketplace.order.enums.OrderStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * Timeline entry per BACKEND_SPEC.md §4.6: {@code { "status": ..., "at": ... }}.
 */
@Data
@Builder
public class OrderStatusEventDto {
    private OrderStatus status;
    private Instant at;
}
