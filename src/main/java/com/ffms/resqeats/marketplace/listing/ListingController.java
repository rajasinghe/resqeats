package com.ffms.resqeats.marketplace.listing;

import com.ffms.resqeats.marketplace.listing.dto.ListingDto;
import com.ffms.resqeats.marketplace.web.PageParams;
import com.ffms.resqeats.marketplace.web.dto.PageEnvelope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/**
 * Customer browse feed per BACKEND_SPEC.md §6.4.
 */
@RestController
@RequestMapping("/listings")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
@Tag(name = "Listings (browse)", description = "Customer listing browse/detail")
public class ListingController {

    private final ListingService listingService;

    @GetMapping
    @Operation(summary = "Browse active listings with embedded restaurant summary")
    public ResponseEntity<PageEnvelope<ListingDto>> browse(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(listingService.browse(
                category, search, maxPrice, sort,
                PageParams.page(page), PageParams.pageSize(pageSize)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single listing with embedded restaurant")
    public ResponseEntity<ListingDto> getById(@PathVariable Long id) {
        return ResponseEntity.ok(listingService.getById(id));
    }
}
