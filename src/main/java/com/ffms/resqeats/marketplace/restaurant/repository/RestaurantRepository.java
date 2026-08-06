package com.ffms.resqeats.marketplace.restaurant.repository;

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

    @Query("""
            SELECT r FROM Restaurant r
            WHERE (:category IS NULL OR LOWER(r.category) = LOWER(:category))
              AND (:search IS NULL
                   OR LOWER(r.name) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(r.category) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Restaurant> browse(@Param("category") String category,
                            @Param("search") String search,
                            Pageable pageable);
}
