package com.ffms.resqeats.marketplace.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * Checkout payload per BACKEND_SPEC.md §6.6. The client sends only listing
 * references + quantities + pickup choice; the server computes prices/totals.
 */
@Data
public class CreateOrderRequest {

    @NotEmpty(message = "at least one item is required")
    @Valid
    private List<Item> items;

    private String pickupTime;

    @Data
    public static class Item {
        @NotNull(message = "required")
        private Long listingId;

        @NotNull(message = "required")
        @Min(value = 1, message = "must be >= 1")
        private Integer quantity;
    }
}
