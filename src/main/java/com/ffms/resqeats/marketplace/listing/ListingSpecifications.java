package com.ffms.resqeats.marketplace.listing;

import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * JPA specifications for the customer browse feed (BACKEND_SPEC.md §6.4).
 * Always constrained to {@code active} listings.
 */
public final class ListingSpecifications {

    private ListingSpecifications() {}

    public static Specification<FoodListing> browse(ListingCategory category, String search, BigDecimal maxPrice) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), ListingStatus.active));

            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("discountedPrice"), maxPrice));
            }
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase() + "%";
                Join<Object, Object> restaurant = root.join("restaurant", JoinType.LEFT);

                List<Predicate> searchPredicates = new ArrayList<>();
                searchPredicates.add(cb.like(cb.lower(root.get("title")), like));
                searchPredicates.add(cb.like(cb.lower(restaurant.get("name")), like));

                // Category match: any enum constant whose name contains the search term.
                List<ListingCategory> matchingCategories = Arrays.stream(ListingCategory.values())
                        .filter(c -> c.name().toLowerCase().contains(search.trim().toLowerCase()))
                        .toList();
                if (!matchingCategories.isEmpty()) {
                    searchPredicates.add(root.get("category").in(matchingCategories));
                }
                predicates.add(cb.or(searchPredicates.toArray(new Predicate[0])));
            }
            // The listing→restaurant join is many-to-one (one row per listing), so no
            // DISTINCT is needed — and avoiding it keeps the derived count query valid.
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
