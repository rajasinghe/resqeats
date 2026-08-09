package com.ffms.resqeats.marketplace.restaurant;

import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.restaurant.dto.RestaurantDto;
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

/**
 * Restaurant browse/detail (BACKEND_SPEC.md §6.3).
 */
@Service
@RequiredArgsConstructor
public class RestaurantService {

    private final RestaurantRepository restaurantRepository;
    private final RestaurantMapper restaurantMapper;

    @Transactional(readOnly = true)
    public PageEnvelope<RestaurantDto> browse(Long districtId, Long cityId, String category,
                                              String search, int page, int pageSize) {
        // "name" is both the entity field and the column, so it is a valid sort
        // key for the native browse query.
        Pageable pageable = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Direction.ASC, "name"));
        ListingCategory cat = parseCategory(category);
        // The query does a bare LIKE, so build the pattern here.
        String q = (search == null || search.isBlank())
                ? null
                : "%" + search.trim().toLowerCase() + "%";
        Page<Restaurant> results = restaurantRepository.browse(districtId, cityId, cat, q, pageable);
        return PageEnvelope.from(results, restaurantMapper::toDto);
    }

    @Transactional(readOnly = true)
    public RestaurantDto getById(Long id) {
        return restaurantRepository.findById(id)
                .map(restaurantMapper::toDto)
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Restaurant not found."));
    }

    /** Category is now a listing enum, so an unknown value is a client error. */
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

    /**
     * The restaurant owned by the authenticated owner. Used to scope owner-only
     * resources (listings, orders, reports).
     */
    @Transactional(readOnly = true)
    public Restaurant requireOwnedRestaurant(Long ownerId) {
        return restaurantRepository.findByOwnerId(ownerId)
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND",
                        "No restaurant is associated with this account."));
    }
}
