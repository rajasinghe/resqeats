package com.ffms.resqeats.marketplace.restaurant.repository;

import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {

    Optional<Restaurant> findByOwnerId(Long ownerId);

    /**
     * Restaurant browse (BACKEND_SPEC.md §6.3). Both filters are optional;
     * {@code :search} arrives already lowercased and {@code %}-wrapped.
     */
    /**
     * Restaurant browse (BACKEND_SPEC.md §6.3). All filters optional;
     * {@code :search} arrives already lowercased and {@code %}-wrapped.
     *
     * <p>{@code :category} matches on what the restaurant actually lists rather
     * than a label typed once at signup, so it cannot go stale and is limited to
     * the real {@link com.ffms.resqeats.marketplace.listing.enums.ListingCategory}
     * values. Archived listings do not count — those are the deleted ones.</p>
     */
    @Query("""
            SELECT r FROM Restaurant r
            LEFT JOIN r.city c
            WHERE (:cityId IS NULL OR c.id = :cityId)
              AND (:districtId IS NULL OR c.districtId = :districtId)
              AND (:category IS NULL OR EXISTS (
                    SELECT 1 FROM FoodListing l
                    WHERE l.restaurantId = r.id
                      AND l.category = :category
                      AND l.status <> com.ffms.resqeats.marketplace.listing.enums.ListingStatus.archived))
              AND (:search IS NULL OR LOWER(r.name) LIKE :search)
            """)
    Page<Restaurant> browse(@Param("districtId") Long districtId,
                            @Param("cityId") Long cityId,
                            @Param("category") ListingCategory category,
                            @Param("search") String search,
                            Pageable pageable);
}
