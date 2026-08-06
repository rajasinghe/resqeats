package com.ffms.resqeats.marketplace.listing;

import com.ffms.resqeats.marketplace.listing.dto.CreateListingRequest;
import com.ffms.resqeats.marketplace.listing.dto.ListingDto;
import com.ffms.resqeats.marketplace.listing.dto.UpdateListingRequest;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Owner listing CRUD per BACKEND_SPEC.md §6.5. Requires owner role; ownership is
 * enforced in the service against the owner's restaurant.
 */
@RestController
@RequestMapping("/owner/listings")
@RequiredArgsConstructor
@PreAuthorize("principal.role == 'MERCHANT_USER'")
@Tag(name = "Listings (owner)", description = "Owner listing CRUD")
public class OwnerListingController {

    private final OwnerListingService ownerListingService;

    @GetMapping
    @Operation(summary = "List the owner's listings (incl. sold_out/archived)")
    public ResponseEntity<PageEnvelope<ListingDto>> list(
            @CurrentUser CustomUserDetails currentUser,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(ownerListingService.listOwn(
                currentUser.getId(), PageParams.page(page), PageParams.pageSize(pageSize)));
    }

    @PostMapping
    @Operation(summary = "Create a listing")
    public ResponseEntity<ListingDto> create(
            @CurrentUser CustomUserDetails currentUser,
            @Valid @RequestBody CreateListingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ownerListingService.create(currentUser.getId(), request));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Update a listing (partial; includes archive/unarchive)")
    public ResponseEntity<ListingDto> update(
            @CurrentUser CustomUserDetails currentUser,
            @PathVariable Long id,
            @RequestBody UpdateListingRequest request) {
        return ResponseEntity.ok(ownerListingService.update(currentUser.getId(), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a listing (soft-delete if referenced by orders)")
    public ResponseEntity<Void> delete(
            @CurrentUser CustomUserDetails currentUser,
            @PathVariable Long id) {
        ownerListingService.delete(currentUser.getId(), id);
        return ResponseEntity.noContent().build();
    }
}
