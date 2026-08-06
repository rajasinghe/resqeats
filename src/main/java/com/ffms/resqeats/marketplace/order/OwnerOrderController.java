package com.ffms.resqeats.marketplace.order;

import com.ffms.resqeats.marketplace.order.dto.OrderDto;
import com.ffms.resqeats.marketplace.order.dto.UpdateStatusRequest;
import com.ffms.resqeats.marketplace.web.PageParams;
import com.ffms.resqeats.marketplace.web.dto.PageEnvelope;
import com.ffms.resqeats.security.CurrentUser;
import com.ffms.resqeats.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
 * Owner order endpoints per BACKEND_SPEC.md §6.7. Requires owner role; ownership
 * enforced in the service against the owner's restaurant.
 */
@RestController
@RequestMapping("/owner/orders")
@RequiredArgsConstructor
@PreAuthorize("principal.role == 'MERCHANT_USER'")
@Tag(name = "Orders (owner)", description = "Owner incoming-order queue + lifecycle")
public class OwnerOrderController {

    private final OrderService orderService;

    @GetMapping
    @Operation(summary = "List the restaurant's orders (newest first)")
    public ResponseEntity<PageEnvelope<OrderDto>> list(
            @CurrentUser CustomUserDetails currentUser,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(orderService.listForOwner(
                currentUser.getId(), status, PageParams.page(page), PageParams.pageSize(pageSize)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one of the restaurant's orders")
    public ResponseEntity<OrderDto> get(
            @CurrentUser CustomUserDetails currentUser,
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.getForOwner(currentUser.getId(), id));
    }

    @PostMapping("/{id}/accept")
    @Operation(summary = "Accept a pending order")
    public ResponseEntity<OrderDto> accept(
            @CurrentUser CustomUserDetails currentUser,
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.accept(currentUser.getId(), id));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject a pending order")
    public ResponseEntity<OrderDto> reject(
            @CurrentUser CustomUserDetails currentUser,
            @PathVariable Long id) {
        return ResponseEntity.ok(orderService.reject(currentUser.getId(), id));
    }

    @PostMapping("/{id}/status")
    @Operation(summary = "Advance order status (accepted→preparing→ready→completed)")
    public ResponseEntity<OrderDto> advance(
            @CurrentUser CustomUserDetails currentUser,
            @PathVariable Long id,
            @Valid @RequestBody UpdateStatusRequest request) {
        return ResponseEntity.ok(orderService.advance(currentUser.getId(), id, request.getStatus()));
    }
}
