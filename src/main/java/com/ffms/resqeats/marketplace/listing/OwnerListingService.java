package com.ffms.resqeats.marketplace.listing;

import com.ffms.resqeats.marketplace.listing.dto.CreateListingRequest;
import com.ffms.resqeats.marketplace.listing.dto.ListingDto;
import com.ffms.resqeats.marketplace.listing.dto.UpdateListingRequest;
import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import com.ffms.resqeats.marketplace.listing.repository.FoodListingRepository;
import com.ffms.resqeats.marketplace.order.repository.MktOrderRepository;
import com.ffms.resqeats.marketplace.restaurant.RestaurantService;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.web.ApiException;
import com.ffms.resqeats.marketplace.web.dto.PageEnvelope;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Owner listing CRUD per BACKEND_SPEC.md §6.5. All operations are scoped to the
 * authenticated owner's restaurant.
 */
@Service
@RequiredArgsConstructor
public class OwnerListingService {

    private final FoodListingRepository listingRepository;
    private final MktOrderRepository orderRepository;
    private final RestaurantService restaurantService;
    private final ListingMapper listingMapper;

    @Transactional(readOnly = true)
    public PageEnvelope<ListingDto> listOwn(Long ownerId, int page, int pageSize) {
        Restaurant restaurant = restaurantService.requireOwnedRestaurant(ownerId);
        Pageable pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<FoodListing> results = listingRepository.findByRestaurantId(restaurant.getId(), pageable);
        return new PageEnvelope<>(
                results.getContent().stream().map(listingMapper::toDto).toList(),
                new PageEnvelope.Pagination(results.getNumber() + 1, results.getSize(),
                        results.getTotalElements(), results.getTotalPages()));
    }

    @Transactional
    public ListingDto create(Long ownerId, CreateListingRequest req) {
        Restaurant restaurant = restaurantService.requireOwnedRestaurant(ownerId);
        ListingCategory category = parseCategory(req.getCategory());
        validatePrices(req.getOriginalPrice(), req.getDiscountedPrice());
        validateFuture(req.getExpiresAt());

        FoodListing listing = FoodListing.builder()
                .restaurantId(restaurant.getId())
                .title(req.getTitle())
                .description(req.getDescription())
                .category(category)
                .imageUrl(req.getImageUrl())
                .originalPrice(req.getOriginalPrice())
                .discountedPrice(req.getDiscountedPrice())
                .quantityAvailable(req.getQuantityAvailable())
                .expiresAt(req.getExpiresAt())
                .co2SavedKg(req.getCo2SavedKg())
                .status(ListingStatus.active)
                .build();
        listing.syncStatusWithStock();
        return listingMapper.toDto(listingRepository.save(listing));
    }

    @Transactional
    public ListingDto update(Long ownerId, Long listingId, UpdateListingRequest req) {
        FoodListing listing = requireOwnedListing(ownerId, listingId);

        if (req.getTitle() != null) listing.setTitle(req.getTitle());
        if (req.getDescription() != null) listing.setDescription(req.getDescription());
        if (req.getCategory() != null) listing.setCategory(parseCategory(req.getCategory()));
        if (req.getImageUrl() != null) listing.setImageUrl(req.getImageUrl());
        if (req.getOriginalPrice() != null) listing.setOriginalPrice(req.getOriginalPrice());
        if (req.getDiscountedPrice() != null) listing.setDiscountedPrice(req.getDiscountedPrice());
        if (req.getExpiresAt() != null) listing.setExpiresAt(req.getExpiresAt());
        if (req.getCo2SavedKg() != null) listing.setCo2SavedKg(req.getCo2SavedKg());

        if (req.getQuantityAvailable() != null) {
            if (req.getQuantityAvailable() < 0) {
                throw ApiException.validation("quantityAvailable must be >= 0.", null);
            }
            listing.setQuantityAvailable(req.getQuantityAvailable());
        }

        validatePrices(listing.getOriginalPrice(), listing.getDiscountedPrice());

        if (req.getStatus() != null) {
            listing.setStatus(parseStatus(req.getStatus()));
        }
        // Reconcile active/sold_out with stock; syncStatusWithStock() preserves 'archived'.
        listing.syncStatusWithStock();
        return listingMapper.toDto(listingRepository.save(listing));
    }

    @Transactional
    public void delete(Long ownerId, Long listingId) {
        FoodListing listing = requireOwnedListing(ownerId, listingId);
        // Soft-delete (archive) if referenced by any order; hard-delete otherwise (§6.5).
        boolean referenced = orderRepository.findByRestaurantId(listing.getRestaurantId()).stream()
                .flatMap(o -> o.getItems().stream())
                .anyMatch(i -> listingId.equals(i.getListingId()));
        if (referenced) {
            listing.setStatus(ListingStatus.archived);
            listingRepository.save(listing);
        } else {
            listingRepository.delete(listing);
        }
    }

    // ---- helpers ----

    private FoodListing requireOwnedListing(Long ownerId, Long listingId) {
        Restaurant restaurant = restaurantService.requireOwnedRestaurant(ownerId);
        FoodListing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> ApiException.notFound("LISTING_NOT_FOUND", "Listing not found."));
        if (!listing.getRestaurantId().equals(restaurant.getId())) {
            throw ApiException.notResourceOwner();
        }
        return listing;
    }

    private ListingCategory parseCategory(String category) {
        try {
            return ListingCategory.valueOf(category.trim());
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw ApiException.validation("Invalid category.", null);
        }
    }

    private ListingStatus parseStatus(String status) {
        try {
            return ListingStatus.valueOf(status.trim());
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw ApiException.validation("Invalid status.", null);
        }
    }

    private void validatePrices(BigDecimal original, BigDecimal discounted) {
        if (discounted.signum() < 0) {
            throw ApiException.invalidPrice("discountedPrice must be >= 0.");
        }
        if (discounted.compareTo(original) >= 0) {
            throw ApiException.invalidPrice("discountedPrice must be less than originalPrice.");
        }
    }

    private void validateFuture(Instant expiresAt) {
        if (expiresAt == null || !expiresAt.isAfter(Instant.now())) {
            throw ApiException.validation("expiresAt must be in the future.", null);
        }
    }
}
