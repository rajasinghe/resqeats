package com.ffms.resqeats.marketplace.order;

import com.ffms.resqeats.marketplace.order.dto.CreateOrderRequest;
import com.ffms.resqeats.marketplace.order.dto.OrderDto;
import com.ffms.resqeats.marketplace.web.PageParams;
import com.ffms.resqeats.marketplace.web.dto.PageEnvelope;
import com.ffms.resqeats.security.CurrentUser;
import com.ffms.resqeats.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer order endpoints per BACKEND_SPEC.md §6.6. Replaces the legacy OrderController.
 */
@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
@Tag(name = "Orders (customer)", description = "Customer order placement/tracking")
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @Operation(summary = "Place an order")
    @PreAuthorize("principal.role == 'CUSTOMER_USER'")
    public ResponseEntity<OrderDto> place(
            @CurrentUser CustomUserDetails currentUser,
            @Valid @RequestBody CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.placeOrder(currentUser.getId(), request));
    }

    @GetMapping
    @Operation(summary = "List the customer's orders (newest first)")
    @PreAuthorize("principal.role == 'CUSTOMER_USER'")
    public ResponseEntity<PageEnvelope<OrderDto>> list(
            @CurrentUser CustomUserDetails currentUser,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(orderService.listForCustomer(
                currentUser.getId(), status, PageParams.page(page), PageParams.pageSize(pageSize)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one of the customer's orders")
    @PreAuthorize("principal.role == 'CUSTOMER_USER'")
    public ResponseEntity<OrderDto> get(
            @CurrentUser CustomUserDetails currentUser,
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.getForCustomer(currentUser.getId(), id));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel a pending order")
    @PreAuthorize("principal.role == 'CUSTOMER_USER'")
    public ResponseEntity<OrderDto> cancel(
            @CurrentUser CustomUserDetails currentUser,
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.cancel(currentUser.getId(), id));
    }
}
