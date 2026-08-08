package com.ffms.resqeats.marketplace.seed;

import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import com.ffms.resqeats.marketplace.listing.repository.FoodListingRepository;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
import com.ffms.resqeats.user.entity.User;
import com.ffms.resqeats.user.enums.UserRole;
import com.ffms.resqeats.user.enums.UserStatus;
import com.ffms.resqeats.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/**
 * Seeds demo data for parity with the frontend mock (BACKEND_SPEC.md §15).
 * Dev-only and idempotent (skips if the demo customer already exists).
 */
@Component
@Profile("dev")
@RequiredArgsConstructor
@Slf4j
public class MarketplaceSeeder implements ApplicationRunner {

    private static final String DEMO_PASSWORD = "password123";

    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final FoodListingRepository listingRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
       // restaurantRepository.deleteAll();
        //userRepository.deleteAll();
        //listingRepository.deleteAll();
        if (userRepository.existsByEmail("customer@resqeats.com")) {
            log.info("Marketplace seed data already present; skipping.");
            return;
        }
        log.info("Seeding marketplace demo data...");
//
//        createCustomer("customer@resqeats.com", "Alex Rivera");
//
//        Restaurant tartine = createOwnerWithRestaurant("owner@resqeats.com", "Marie Laurent",
//                "Tartine Bakery", "Bakery", "214 Market St, San Francisco, CA",
//                "Artisan sourdough and pastries baked fresh daily.", new BigDecimal("4.8"));
//        Restaurant burger = createOwnerWithRestaurant("owner.burger@resqeats.com", "Sam Cole",
//                "Burger Lounge", "Meals", "88 Mission St, San Francisco, CA",
//                "Handcrafted burgers and sides.", new BigDecimal("4.5"));
//        Restaurant greenleaf = createOwnerWithRestaurant("owner.greenleaf@resqeats.com", "Priya Nair",
//                "Green Leaf Cafe", "Produce", "512 Valencia St, San Francisco, CA",
//                "Farm-fresh salads and seasonal produce.", new BigDecimal("4.6"));
//        Restaurant sakura = createOwnerWithRestaurant("owner.sakura@resqeats.com", "Kenji Sato",
//                "Sakura Sushi", "Meals", "9 Kearny St, San Francisco, CA",
//                "Fresh sushi and Japanese classics.", new BigDecimal("4.7"));
//        Restaurant sweetco = createOwnerWithRestaurant("owner.sweetco@resqeats.com", "Nora Bright",
//                "Sweet & Co Patisserie", "Desserts", "301 Hayes St, San Francisco, CA",
//                "French patisserie and desserts.", new BigDecimal("4.9"));
//        Restaurant harvest = createOwnerWithRestaurant("owner.harvest@resqeats.com", "Diego Ramos",
//                "Harvest Grocer", "Groceries", "45 Divisadero St, San Francisco, CA",
//                "Neighborhood grocer rescuing surplus goods.", new BigDecimal("4.4"));
//
//        // ~12 listings across all six categories.
//        listing(tartine, "Artisan Sourdough Loaf", "A perfect crust sourdough loaf, baked this morning.",
//                ListingCategory.Bakery, "12.00", "4.50", 6, 8, "1.10");
//        listing(tartine, "Cinnamon Roll Six-Pack", "Six warm cinnamon rolls with cream cheese glaze.",
//                ListingCategory.Bakery, "18.00", "7.50", 5, 6, "1.00");
//        listing(tartine, "Assorted Croissant Box", "A dozen buttery croissants — plain and almond.",
//                ListingCategory.Bakery, "24.00", "9.00", 4, 5, "1.30");
//
//        listing(burger, "Classic Cheeseburger Combo", "Cheeseburger with fries, boxed for pickup.",
//                ListingCategory.Meals, "15.00", "6.50", 8, 4, "2.00");
//        listing(burger, "Veggie Burger Meal", "Plant-based burger with a side salad.",
//                ListingCategory.Meals, "14.00", "6.00", 6, 4, "1.60");
//
//        listing(greenleaf, "Garden Salad Box", "Mixed greens, seasonal veg and house dressing.",
//                ListingCategory.Produce, "11.00", "4.00", 10, 5, "0.80");
//        listing(greenleaf, "Seasonal Veg Rescue Box", "Assorted surplus vegetables — great for soups.",
//                ListingCategory.Produce, "16.00", "5.50", 7, 10, "2.40");
//
//        listing(sakura, "Sushi Platter (12 pc)", "Chef's selection of nigiri and rolls.",
//                ListingCategory.Meals, "26.00", "11.00", 5, 3, "1.90");
//
//        listing(sweetco, "Mixed Pastry Box", "An assortment of the day's remaining pastries.",
//                ListingCategory.Desserts, "22.00", "8.00", 6, 6, "1.20");
//        listing(sweetco, "Chocolate Eclair Four-Pack", "Four cream-filled chocolate eclairs.",
//                ListingCategory.Desserts, "16.00", "6.00", 5, 6, "0.90");
//
//        listing(harvest, "Pantry Rescue Bag", "A mix of near-date pantry staples.",
//                ListingCategory.Groceries, "20.00", "7.00", 12, 24, "3.00");
//        listing(harvest, "Cold-Pressed Juice Pack", "Four bottles of surplus cold-pressed juice.",
//                ListingCategory.Drinks, "18.00", "6.50", 9, 12, "1.10");
//
//        log.info("Marketplace demo data seeded (2 demo accounts, 6 restaurants, 12 listings).");
//    }
    }

    private void createCustomer(String email, String name) {
        userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
                .role(UserRole.CUSTOMER_USER)
                .name(name)
                .status(UserStatus.ACTIVE)
                .build());
    }

//    private Restaurant createOwnerWithRestaurant(String email, String ownerName, String name,
//                                                 String category, String address, String description,
//                                                 BigDecimal rating) {
//        User owner = userRepository.save(User.builder()
//                .email(email)
//                .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
//                .role(UserRole.MERCHANT_USER)
//                .firstName(ownerName)
//                .status(UserStatus.ACTIVE)
//                .emailVerified(true)
//                .build());
//        return restaurantRepository.save(Restaurant.builder()
//                .ownerId(owner.getId())
//                .name(name)
//                .category(category)
//                .address(address)
//                .imageUrl("https://picsum.photos/seed/" + owner.getId() + "/800/600")
//                .rating(rating)
//                .description(description)
//                .build());
//    }

    private void listing(Restaurant restaurant, String title, String description, ListingCategory category,
                         String originalPrice, String discountedPrice, int quantity, int expiresInHours,
                         String co2SavedKg) {
        FoodListing listing = FoodListing.builder()
                .restaurantId(restaurant.getId())
                .title(title)
                .description(description)
                .category(category)
                .imageUrl("https://picsum.photos/seed/" + title.hashCode() + "/800/600")
                .originalPrice(new BigDecimal(originalPrice))
                .discountedPrice(new BigDecimal(discountedPrice))
                .quantityAvailable(quantity)
                .expiresAt(Instant.now().plus(Duration.ofHours(expiresInHours)))
                .co2SavedKg(new BigDecimal(co2SavedKg))
                .status(ListingStatus.active)
                .build();
        listingRepository.save(listing);
    }
}
