package com.ffms.resqeats.marketplace;

import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import com.ffms.resqeats.marketplace.listing.repository.FoodListingRepository;
import com.ffms.resqeats.marketplace.notification.entity.Notification;
import com.ffms.resqeats.marketplace.notification.enums.NotificationType;
import com.ffms.resqeats.marketplace.notification.repository.MktNotificationRepository;
import com.ffms.resqeats.marketplace.order.entity.Order;
import com.ffms.resqeats.marketplace.order.entity.OrderItem;
import com.ffms.resqeats.marketplace.order.enums.OrderStatus;
import com.ffms.resqeats.marketplace.order.repository.MktOrderRepository;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises the hand-written repository queries against MySQL.
 *
 * <p>Hibernate parses JPQL at startup, so typos surface early — but the
 * optional-filter guards ({@code :param IS NULL OR ...}), the derived count
 * queries behind {@code Page}, and how a join over an element collection
 * aggregates are all only observable once the statement actually runs.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class RepositoryQueryTest {

    @Autowired MktOrderRepository orderRepo;
    @Autowired MktNotificationRepository notificationRepo;
    @Autowired RestaurantRepository restaurantRepo;
    @Autowired FoodListingRepository listingRepo;

    private static final long CUSTOMER_ID = 999_100L;
    private static final long LISTING_ID = 999_200L;

    private Long restaurantId;

    @BeforeEach
    void seed() {
        orderRepo.deleteAll();
        notificationRepo.deleteAll();

        Restaurant restaurant = restaurantRepo.save(Restaurant.builder()
                .ownerId(999_101L)
                .name("Query Test Diner")
                .address("2 Test Lane")
                .rating(BigDecimal.ZERO)
                .description("")
                .build());
        restaurantId = restaurant.getId();

        saveOrder(OrderStatus.pending, new BigDecimal("500.00"), LISTING_ID);
        saveOrder(OrderStatus.completed, new BigDecimal("1200.00"), LISTING_ID);
        saveOrder(OrderStatus.cancelled, new BigDecimal("300.00"), 999_999L);

        notificationRepo.save(notification("Read one", true));
        notificationRepo.save(notification("Unread one", false));
        notificationRepo.save(notification("Unread two", false));
    }

    private void saveOrder(OrderStatus status, BigDecimal total, long listingId) {
        orderRepo.save(Order.builder()
                .customerId(CUSTOMER_ID)
                .customerName("Query Tester")
                .restaurantId(restaurantId)
                .restaurantName("Query Test Diner")
                .items(List.of(OrderItem.builder()
                        .listingId(listingId)
                        .title("Line item")
                        .unitPrice(total)
                        .quantity(1)
                        .co2SavedKg(new BigDecimal("1.00"))
                        .build()))
                .total(total)
                .status(status)
                .build());
    }

    private Notification notification(String title, boolean read) {
        return Notification.builder()
                .userId(CUSTOMER_ID)
                .type(NotificationType.order_update)
                .title(title)
                .message(title)
                .read(read)
                .build();
    }

    @Nested
    @DisplayName("Orders — optional status filter")
    class Orders {

        @Test
        @DisplayName("null status returns every order for the customer")
        void customerNullStatus() {
            var page = orderRepo.findForCustomer(CUSTOMER_ID, null, PageRequest.of(0, 20));
            assertThat(page.getTotalElements()).isEqualTo(3);
        }

        @Test
        @DisplayName("status narrows the result and the derived count agrees")
        void customerWithStatus() {
            var page = orderRepo.findForCustomer(CUSTOMER_ID, OrderStatus.completed, PageRequest.of(0, 20));
            assertThat(page.getContent()).hasSize(1);
            assertThat(page.getTotalElements()).isEqualTo(1);
            assertThat(page.getContent().get(0).getStatus()).isEqualTo(OrderStatus.completed);
        }

        @Test
        @DisplayName("restaurant view, both filter modes")
        void restaurantView() {
            assertThat(orderRepo.findForRestaurant(restaurantId, null, PageRequest.of(0, 20))
                    .getTotalElements()).isEqualTo(3);
            assertThat(orderRepo.findForRestaurant(restaurantId, OrderStatus.pending, PageRequest.of(0, 20))
                    .getTotalElements()).isEqualTo(1);
        }

        @Test
        @DisplayName("an unmatched status yields an empty page, not an error")
        void unmatchedStatus() {
            assertThat(orderRepo.findForCustomer(CUSTOMER_ID, OrderStatus.ready, PageRequest.of(0, 20))
                    .getTotalElements()).isZero();
        }

        @Test
        @DisplayName("paging works with ORDER BY inside the native statement")
        void paging() {
            var page = orderRepo.findForCustomer(CUSTOMER_ID, null, PageRequest.of(0, 2));
            assertThat(page.getContent()).hasSize(2);
            assertThat(page.getTotalElements()).isEqualTo(3);
            assertThat(page.getTotalPages()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("Listing references — replaces loading every order in memory")
    class ListingReferences {

        @Test
        @DisplayName("counts only lines pointing at the listing")
        void countsReferencingLines() {
            assertThat(orderRepo.countOrderLinesForListing(LISTING_ID)).isEqualTo(2);
            assertThat(orderRepo.countOrderLinesForListing(999_999L)).isEqualTo(1);
            assertThat(orderRepo.countOrderLinesForListing(1L)).isZero();
        }
    }

    @Nested
    @DisplayName("Notifications — optional unread filter")
    class Notifications {

        @Test
        @DisplayName("unreadOnly=false returns all")
        void all() {
            assertThat(notificationRepo.findForUser(CUSTOMER_ID, false, PageRequest.of(0, 20))
                    .getTotalElements()).isEqualTo(3);
        }

        @Test
        @DisplayName("unreadOnly=true drops the read ones")
        void unreadOnly() {
            var page = notificationRepo.findForUser(CUSTOMER_ID, true, PageRequest.of(0, 20));
            assertThat(page.getTotalElements()).isEqualTo(2);
            assertThat(page.getContent()).allMatch(n -> !n.isRead());
        }
    }

    @Nested
    @DisplayName("Restaurants — optional filters, category derived from listings")
    class Restaurants {

        @BeforeEach
        void seedListings() {
            listingRepo.deleteAll();
            // One Bakery listing, and one archived Desserts listing that must not
            // make the restaurant show up under Desserts.
            saveListing(ListingCategory.Bakery, ListingStatus.active);
            saveListing(ListingCategory.Desserts, ListingStatus.archived);
        }

        private void saveListing(ListingCategory category, ListingStatus status) {
            listingRepo.save(FoodListing.builder()
                    .restaurantId(restaurantId)
                    .title(category + " item")
                    .description("seed")
                    .category(category)
                    .originalPrice(new BigDecimal("500.00"))
                    .discountedPrice(new BigDecimal("200.00"))
                    .quantityAvailable(3)
                    .expiresAt(Instant.now().plus(6, ChronoUnit.HOURS))
                    .co2SavedKg(new BigDecimal("1.00"))
                    .status(status)
                    .build());
        }

        @Test
        @DisplayName("no filters, sorted by name")
        void noFilters() {
            var page = restaurantRepo.browse(null, null, null, null,
                    PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "name")));
            assertThat(page.getContent()).isNotEmpty();
        }

        @Test
        @DisplayName("matches on the categories the restaurant actually lists")
        void byDerivedCategory() {
            assertThat(restaurantRepo.browse(null, null, ListingCategory.Bakery, null, PageRequest.of(0, 20))
                    .getContent())
                    .anyMatch(r -> r.getId().equals(restaurantId));

            // Never listed Produce at all.
            assertThat(restaurantRepo.browse(null, null, ListingCategory.Produce, null, PageRequest.of(0, 20))
                    .getContent())
                    .noneMatch(r -> r.getId().equals(restaurantId));
        }

        @Test
        @DisplayName("archived listings do not keep a category alive")
        void archivedDoesNotCount() {
            assertThat(restaurantRepo.browse(null, null, ListingCategory.Desserts, null, PageRequest.of(0, 20))
                    .getContent())
                    .noneMatch(r -> r.getId().equals(restaurantId));
        }

        @Test
        @DisplayName("search matches the name via a pre-wrapped LIKE pattern")
        void bySearch() {
            assertThat(restaurantRepo.browse(null, null, null, "%query test%", PageRequest.of(0, 20)).getContent())
                    .anyMatch(r -> r.getId().equals(restaurantId));

            assertThat(restaurantRepo.browse(null, null, null, "%nothing matches this%", PageRequest.of(0, 20))
                    .getTotalElements()).isZero();
        }
    }
}
