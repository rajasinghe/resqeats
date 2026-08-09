package com.ffms.resqeats.marketplace.listing;

import com.ffms.resqeats.marketplace.listing.dto.ListingDto;
import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import com.ffms.resqeats.marketplace.listing.repository.FoodListingRepository;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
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
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Customer-facing listing browse/detail (BACKEND_SPEC.md §6.4).
 */
@Service
@RequiredArgsConstructor
public class ListingService {

    private final FoodListingRepository listingRepository;
    private final RestaurantRepository restaurantRepository;
    private final ListingMapper listingMapper;

    /**
     * @param districtId optional; restricts to restaurants in that district
     * @param cityId     optional; narrows further to a single city
     */
    @Transactional(readOnly = true)
    public PageEnvelope<ListingDto> browse(Long districtId, Long cityId, String category, String search,
                                           BigDecimal maxPrice, String sort, int page, int pageSize) {
        ListingCategory cat = parseCategory(category);
        Pageable pageable = PageRequest.of(page - 1, pageSize, resolveSort(sort));
        Page<FoodListing> results = listingRepository.browse(
                districtId, cityId, cat, likePattern(search), maxPrice, Instant.now(), pageable);
        return toEnvelope(results);
    }

    @Transactional(readOnly = true)
    public ListingDto getById(Long id) {
        FoodListing listing = listingRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("LISTING_NOT_FOUND", "Listing not found."));
        Restaurant restaurant = restaurantRepository.findById(listing.getRestaurantId()).orElse(null);
        return listingMapper.toDtoWithRestaurant(listing, restaurant);
    }

    @Transactional(readOnly = true)
    public PageEnvelope<ListingDto> listByRestaurant(Long restaurantId, int page, int pageSize) {
        if (!restaurantRepository.existsById(restaurantId)) {
            throw ApiException.notFound("RESTAURANT_NOT_FOUND", "Restaurant not found.");
        }
        Pageable pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<FoodListing> results = listingRepository.findByRestaurantIdAndStatus(
                restaurantId, ListingStatus.active, pageable);
        return toEnvelope(results);
    }

    // ---- helpers ----

    private PageEnvelope<ListingDto> toEnvelope(Page<FoodListing> results) {
        // Batch-load restaurants to avoid N+1 when building embedded summaries.
        List<Long> restaurantIds = results.getContent().stream()
                .map(FoodListing::getRestaurantId).distinct().toList();
        Map<Long, Restaurant> byId = restaurantRepository.findAllById(restaurantIds).stream()
                .collect(Collectors.toMap(Restaurant::getId, Function.identity()));

        List<ListingDto> data = results.getContent().stream()
                .map(l -> listingMapper.toDtoWithRestaurant(l, byId.get(l.getRestaurantId())))
                .toList();
        return new PageEnvelope<>(data, new PageEnvelope.Pagination(
                results.getNumber() + 1, results.getSize(),
                results.getTotalElements(), results.getTotalPages()));
    }

    private ListingCategory parseCategory(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        try {
            return ListingCategory.valueOf(category.trim());
        } catch (IllegalArgumentException ex) {
            throw ApiException.validation("Invalid category.", null);
        }
    }

    /** Wrap a search term for SQL LIKE, or null when no search was given. */
    private String likePattern(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        return "%" + search.trim().toLowerCase() + "%";
    }

    /**
     * Sort keys are entity field names — browse is JPQL, so Spring Data resolves
     * them against the model and an unknown one fails loudly rather than being
     * pasted into SQL.
     *
     * <p>The allow-list still matters: an unrecognised {@code sort} value falls
     * through to the default instead of reaching the query at all.</p>
     */
    private Sort resolveSort(String sort) {
        if (sort == null) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        return switch (sort) {
            case "expiringSoon" -> Sort.by(Sort.Direction.ASC, "expiresAt");
            case "priceAsc" -> Sort.by(Sort.Direction.ASC, "discountedPrice");
            case "priceDesc" -> Sort.by(Sort.Direction.DESC, "discountedPrice");
            case "newest" -> Sort.by(Sort.Direction.DESC, "createdAt");
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };
    }
}
