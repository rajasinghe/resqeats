package com.ffms.resqeats.marketplace.order;

import com.ffms.resqeats.marketplace.order.dto.OrderDto;
import com.ffms.resqeats.marketplace.order.dto.OrderItemDto;
import com.ffms.resqeats.marketplace.order.dto.OrderStatusEventDto;
import com.ffms.resqeats.marketplace.order.entity.Order;
import org.springframework.stereotype.Component;

@Component
public class OrderMapper {

    public OrderDto toDto(Order order) {
        return OrderDto.builder()
                .id(String.valueOf(order.getId()))
                .customerId(String.valueOf(order.getCustomerId()))
                .customerName(order.getCustomerName())
                .restaurantId(String.valueOf(order.getRestaurantId()))
                .restaurantName(order.getRestaurantName())
                .items(order.getItems().stream().map(i -> OrderItemDto.builder()
                        .listingId(String.valueOf(i.getListingId()))
                        .title(i.getTitle())
                        .imageUrl(i.getImageUrl())
                        .unitPrice(i.getUnitPrice())
                        .quantity(i.getQuantity())
                        .build()).toList())
                .total(order.getTotal())
                .status(order.getStatus())
                .statusHistory(order.getStatusHistory().stream().map(e -> OrderStatusEventDto.builder()
                        .status(e.getStatus())
                        .at(e.getAt())
                        .build()).toList())
                .pickupTime(order.getPickupTime())
                .createdAt(order.getCreatedAt())
                .build();
    }
}
