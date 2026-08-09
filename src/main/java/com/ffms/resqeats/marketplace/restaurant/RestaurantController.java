package com.ffms.resqeats.marketplace.restaurant;

import com.ffms.resqeats.marketplace.listing.ListingService;
import com.ffms.resqeats.marketplace.listing.dto.ListingDto;
import com.ffms.resqeats.marketplace.restaurant.dto.RestaurantDto;
import com.ffms.resqeats.marketplace.web.PageParams;
import com.ffms.resqeats.marketplace.web.dto.PageEnvelope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Restaurant browse/detail per BACKEND_SPEC.md §6.3.
 */
@RestController
@RequestMapping("/restaurants")
@RequiredArgsConstructor
@Tag(name = "Restaurants (browse)", description = "Restaurant browse/detail")
public class RestaurantController {

    private final RestaurantService restaurantService;
    private final ListingService listingService;

    @GetMapping
    @Operation(summary = "List/browse restaurants")
    public ResponseEntity<PageEnvelope<RestaurantDto>> browse(
            @RequestParam(required = false) Long districtId,
            @RequestParam(required = false) Long cityId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(restaurantService.browse(
                districtId, cityId, category, search,
                PageParams.page(page), PageParams.pageSize(pageSize)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single restaurant")
    public ResponseEntity<RestaurantDto> getById(@PathVariable Long id) {
        return ResponseEntity.ok(restaurantService.getById(id));
    }

    @GetMapping("/{id}/listings")
    @Operation(summary = "List active listings for a restaurant (customer view)")
    public ResponseEntity<PageEnvelope<ListingDto>> listings(
            @PathVariable Long id,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(listingService.listByRestaurant(
                id, PageParams.page(page), PageParams.pageSize(pageSize)));
    }
}
