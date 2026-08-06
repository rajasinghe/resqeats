package com.ffms.resqeats.marketplace.listing.repository;

import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FoodListingRepository
        extends JpaRepository<FoodListing, Long>, JpaSpecificationExecutor<FoodListing> {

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
