package com.ffms.resqeats.marketplace.listing;

import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import com.ffms.resqeats.marketplace.listing.repository.FoodListingRepository;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
import com.ffms.resqeats.marketplace.web.dto.PageEnvelope;
import com.ffms.resqeats.marketplace.listing.dto.ListingDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Covers the native browse query (BACKEND_SPEC.md §6.4).
 *
 * <p>Native SQL is not checked at compile time, and the parts most likely to
 * break — binding a null into {@code :param IS NULL OR ...}, and appending a
 * sort to a native statement — only fail when the statement actually reaches
 * MySQL. So these run against the real database.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class ListingBrowseQueryTest {

    @Autowired ListingService listingService;
    @Autowired FoodListingRepository listingRepo;
    @Autowired RestaurantRepository restaurantRepo;

    private Long restaurantId;

    @BeforeEach
    void seed() {
        listingRepo.deleteAll();

        Restaurant restaurant = restaurantRepo.save(Restaurant.builder()
                .ownerId(999_001L)
                .name("Browse Test Kitchen")
                .address("1 Test Road")
                .rating(BigDecimal.ZERO)
                .description("")
                .build());
        restaurantId = restaurant.getId();

        // Cheap, expiring soon.
        save("Veg Curry Box", ListingCategory.Meals, new BigDecimal("300.00"),
                Instant.now().plus(2, ChronoUnit.HOURS), ListingStatus.active);
        // Expensive, expiring later.
        save("Seafood Platter", ListingCategory.Meals, new BigDecimal("2500.00"),
                Instant.now().plus(48, ChronoUnit.HOURS), ListingStatus.active);
        // Must never appear: already expired.
        save("Stale Bread", ListingCategory.Bakery, new BigDecimal("100.00"),
                Instant.now().minus(1, ChronoUnit.HOURS), ListingStatus.active);
        // Must never appear: archived.
        save("Archived Box", ListingCategory.Bakery, new BigDecimal("150.00"),
                Instant.now().plus(24, ChronoUnit.HOURS), ListingStatus.archived);
    }

    private void save(String title, ListingCategory category, BigDecimal price,
                      Instant expiresAt, ListingStatus status) {
        listingRepo.save(FoodListing.builder()
                .restaurantId(restaurantId)
                .title(title)
                .description(title)
                .category(category)
                .originalPrice(price.multiply(BigDecimal.valueOf(2)))
                .discountedPrice(price)
                .quantityAvailable(5)
                .expiresAt(expiresAt)
                .co2SavedKg(new BigDecimal("1.00"))
                .status(status)
                .build());
    }

    private List<String> titles(PageEnvelope<ListingDto> envelope) {
        return envelope.getData().stream().map(ListingDto::getTitle).toList();
    }

    @Nested
    @DisplayName("WHERE clause")
    class Filtering {

        @Test
        @DisplayName("excludes expired and archived listings")
        void excludesExpiredAndArchived() {
            var result = listingService.browse(null, null,null, null, null, null, 1, 20);

            assertThat(titles(result)).containsExactlyInAnyOrder("Veg Curry Box", "Seafood Platter");
            // The count query must agree with the row query, or paging misreports.
            assertThat(result.getPagination().getTotal()).isEqualTo(2);
        }

        @Test
        @DisplayName("all filters null — the IS NULL guards bind correctly")
        void allFiltersNull() {
            var result = listingService.browse(null, null,null, null, null, null, 1, 20);
            assertThat(result.getData()).hasSize(2);
        }

        @Test
        @DisplayName("category filter")
        void filtersByCategory() {
            var result = listingService.browse(null, null,"Bakery", null, null, null, 1, 20);
            // Both Bakery rows are expired/archived, so none survive.
            assertThat(result.getData()).isEmpty();

            var meals = listingService.browse(null, null,"Meals", null, null, null, 1, 20);
            assertThat(titles(meals)).containsExactlyInAnyOrder("Veg Curry Box", "Seafood Platter");
        }

        @Test
        @DisplayName("maxPrice filter")
        void filtersByMaxPrice() {
            var result = listingService.browse(null, null,null, null, new BigDecimal("500.00"), null, 1, 20);
            assertThat(titles(result)).containsExactly("Veg Curry Box");
        }

        @Test
        @DisplayName("search matches title, restaurant name and category")
        void searchMatchesAcrossColumns() {
            assertThat(titles(listingService.browse(null, null,null, "seafood", null, null, 1, 20)))
                    .containsExactly("Seafood Platter");

            // Restaurant name comes from the joined table.
            assertThat(listingService.browse(null, null,null, "browse test", null, null, 1, 20).getData())
                    .hasSize(2);

            // Category matching is a plain LIKE on the stored enum name.
            assertThat(listingService.browse(null, null,null, "meals", null, null, 1, 20).getData())
                    .hasSize(2);
        }

        @Test
        @DisplayName("filters combine")
        void filtersCombine() {
            var result = listingService.browse(null, null,"Meals", "curry", new BigDecimal("500.00"), null, 1, 20);
            assertThat(titles(result)).containsExactly("Veg Curry Box");
        }
    }

    @Nested
    @DisplayName("ORDER BY — sort keys must be column names on a native query")
    class Sorting {

        @Test
        @DisplayName("priceAsc / priceDesc")
        void sortsByPrice() {
            assertThat(titles(listingService.browse(null, null,null, null, null, "priceAsc", 1, 20)))
                    .containsExactly("Veg Curry Box", "Seafood Platter");

            assertThat(titles(listingService.browse(null, null,null, null, null, "priceDesc", 1, 20)))
                    .containsExactly("Seafood Platter", "Veg Curry Box");
        }

        @Test
        @DisplayName("expiringSoon")
        void sortsByExpiry() {
            assertThat(titles(listingService.browse(null, null,null, null, null, "expiringSoon", 1, 20)))
                    .containsExactly("Veg Curry Box", "Seafood Platter");
        }

        @Test
        @DisplayName("newest and the unknown-value default both execute")
        void sortsByCreatedAt() {
            assertThat(listingService.browse(null, null,null, null, null, "newest", 1, 20).getData()).hasSize(2);
            // Unknown sort must fall back, not reach SQL.
            assertThat(listingService.browse(null, null,null, null, null, "'; DROP TABLE mkt_food_listing; --", 1, 20)
                    .getData()).hasSize(2);
        }
    }

    @Nested
    @DisplayName("Pagination")
    class Paging {

        @Test
        @DisplayName("page size is honoured and totals come from the count query")
        void paginates() {
            var page1 = listingService.browse(null, null,null, null, null, "priceAsc", 1, 1);

            assertThat(titles(page1)).containsExactly("Veg Curry Box");
            assertThat(page1.getPagination().getPage()).isEqualTo(1);
            assertThat(page1.getPagination().getPageSize()).isEqualTo(1);
            assertThat(page1.getPagination().getTotal()).isEqualTo(2);
            assertThat(page1.getPagination().getTotalPages()).isEqualTo(2);

            var page2 = listingService.browse(null, null,null, null, null, "priceAsc", 2, 1);
            assertThat(titles(page2)).containsExactly("Seafood Platter");
        }
    }
}
