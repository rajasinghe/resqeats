package com.ffms.resqeats.marketplace.listing.repository;

import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface FoodListingRepository extends JpaRepository<FoodListing, Long> {

    /**
     * Customer browse feed (BACKEND_SPEC.md §6.4).
     *
     * <p>Every filter is optional; the {@code :param IS NULL OR ...} guards let a
     * single statement cover all combinations. Expiry and status are part of the
     * WHERE clause on purpose — filtering the returned page instead would run
     * after LIMIT/OFFSET and break both page size and the total count.</p>
     *
     * <p>{@code :search} must arrive already lowercased and wrapped in {@code %}.
     * The category is cast to text so the same term can match the enum name.</p>
     *
     * <p>JPQL rather than native: Spring Data derives the count query for paging
     * (no second copy to keep in sync), Hibernate validates the statement at
     * startup rather than on first request, and {@link Pageable} sorts resolve
     * against entity fields.</p>
     */
    @Query("""
            SELECT l FROM FoodListing l
            LEFT JOIN l.restaurant r
            LEFT JOIN r.city c
            WHERE l.status = com.ffms.resqeats.marketplace.listing.enums.ListingStatus.active
              AND l.expiresAt > :now
              AND (:cityId IS NULL OR c.id = :cityId)
              AND (:districtId IS NULL OR c.districtId = :districtId)
              AND (:category IS NULL OR l.category = :category)
              AND (:maxPrice IS NULL OR l.discountedPrice <= :maxPrice)
              AND (:search IS NULL
                   OR LOWER(l.title) LIKE :search
                   OR LOWER(r.name) LIKE :search
                   OR LOWER(CAST(l.category AS String)) LIKE :search)
            """)
    Page<FoodListing> browse(@Param("districtId") Long districtId,
                             @Param("cityId") Long cityId,
                             @Param("category") ListingCategory category,
                             @Param("search") String search,
                             @Param("maxPrice") BigDecimal maxPrice,
                             @Param("now") Instant now,
                             Pageable pageable);

    Page<FoodListing> findByRestaurantIdAndStatus(Long restaurantId, ListingStatus status, Pageable pageable);

    /** Owner view: everything for the restaurant, including sold_out/archived. */
    Page<FoodListing> findByRestaurantId(Long restaurantId, Pageable pageable);

    long countByRestaurantId(Long restaurantId);

    List<FoodListing> findByRestaurantIdAndStatus(Long restaurantId, ListingStatus status);

    /** Row-locked fetch to prevent overselling during order placement (§14). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM FoodListing l WHERE l.id = :id")
    Optional<FoodListing> findByIdForUpdate(@Param("id") Long id);
}
