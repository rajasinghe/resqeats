package com.ffms.resqeats.marketplace.seed;

import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import com.ffms.resqeats.marketplace.listing.repository.FoodListingRepository;
import com.ffms.resqeats.marketplace.location.entity.City;
import com.ffms.resqeats.marketplace.location.entity.District;
import com.ffms.resqeats.marketplace.location.repository.CityRepository;
import com.ffms.resqeats.marketplace.location.repository.DistrictRepository;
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
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Demo data for the Colombo district: one restaurant in every city, each with
 * ten active listings, plus a couple of customers.
 *
 * <p>Dev profile only, and idempotent — it checks for the first owner and does
 * nothing if the data is already there, so restarts are safe.</p>
 *
 * <p>Because passwords are stored as BCrypt hashes and cannot be read back, the
 * seeder writes {@code seed-credentials.txt} in the working directory listing
 * every account it created. Regenerated on each fresh seed, so it can never
 * drift from what is actually in the database.</p>
 */
@Component
@Profile("dev")
@Order(2) // after LocationSeeder: restaurants need their city to exist
@RequiredArgsConstructor
@Slf4j
public class ColomboDemoSeeder implements ApplicationRunner {

    /** Same for every seeded account — this is demo data, not a secret. */
    private static final String DEMO_PASSWORD = "password123";

    private static final String CREDENTIALS_FILE = "seed-credentials.txt";
    private static final int LISTINGS_PER_SHOP = 10;

    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final FoodListingRepository listingRepository;
    private final DistrictRepository districtRepository;
    private final CityRepository cityRepository;
    private final PasswordEncoder passwordEncoder;

    /** One shop per Colombo city. Slug keeps the demo email short and typeable. */
    private record Shop(String city, String slug, String restaurant, String street, String about) { }

    private static final List<Shop> SHOPS = List.of(
            new Shop("Colombo", "colombo", "Galle Face Grill", "12 Galle Road, Colombo 03",
                    "Seafood and grills by the promenade."),
            new Shop("Dehiwala-Mount Lavinia", "dehiwala", "Mount Lavinia Bake House", "45 Hotel Road, Mount Lavinia",
                    "Coastal bakery famous for its evening short eats."),
            new Shop("Moratuwa", "moratuwa", "Katubedda Kitchen", "8 Galle Road, Katubedda",
                    "Home-style rice and curry near the campus."),
            new Shop("Sri Jayawardenepura Kotte", "kotte", "Kotte Curry House", "22 Pagoda Road, Kotte",
                    "Traditional Sri Lankan curries cooked fresh daily."),
            new Shop("Kolonnawa", "kolonnawa", "Kolonnawa Food Corner", "3 Gothatuwa Road, Kolonnawa",
                    "Busy roadside kitchen serving kottu till late."),
            new Shop("Kaduwela", "kaduwela", "Kaduwela Rice & Curry", "76 Avissawella Road, Kaduwela",
                    "Buffet-style lunch packets for the commuter crowd."),
            new Shop("Homagama", "homagama", "Homagama Hoppers", "14 High Level Road, Homagama",
                    "Hoppers, string hoppers and pol sambol every evening."),
            new Shop("Maharagama", "maharagama", "Maharagama Sweet House", "101 High Level Road, Maharagama",
                    "Sweets, watalappan and celebration cakes."),
            new Shop("Kesbewa", "kesbewa", "Kesbewa Lunch Hut", "5 Bandaragama Road, Kesbewa",
                    "Simple, generous lunch packets."),
            new Shop("Piliyandala", "piliyandala", "Piliyandala Bake Point", "30 Moratuwa Road, Piliyandala",
                    "Neighbourhood bakery with an evening surplus counter."),
            new Shop("Nugegoda", "nugegoda", "Nugegoda Food Studio", "88 Stanley Thilakaratne Mw, Nugegoda",
                    "Modern Sri Lankan plates and rice bowls."),
            new Shop("Battaramulla", "battaramulla", "Battaramulla Green Bowl", "17 Pannipitiya Road, Battaramulla",
                    "Vegetarian and produce boxes sourced weekly."),
            new Shop("Rajagiriya", "rajagiriya", "Rajagiriya Roti Hut", "9 Nawala Road, Rajagiriya",
                    "Pol roti, kottu and devilled dishes."),
            new Shop("Hanwella", "hanwella", "Hanwella Village Kitchen", "2 Low Level Road, Hanwella",
                    "Village recipes, clay-pot cooking."),
            new Shop("Avissawella", "avissawella", "Avissawella Tea Room", "40 Ratnapura Road, Avissawella",
                    "Tea, buns and short eats for the hill road."));

    /** Pool the shops draw from; each takes a rotating window so menus differ. */
    private record Item(String title, String about, ListingCategory category,
                        String original, String discounted, String co2) { }

    private static final List<Item> MENU = List.of(
            new Item("Rice & Curry Surprise Box", "Today's unsold rice with three curries.", ListingCategory.Meals, "650", "260", "1.40"),
            new Item("Chicken Kottu Portion", "Fresh kottu from the evening batch.", ListingCategory.Meals, "850", "380", "1.20"),
            new Item("Vegetable Kottu Portion", "Godamba roti chopped with seasonal veg.", ListingCategory.Meals, "700", "300", "1.10"),
            new Item("Lamprais Parcel", "Dutch-burgher style baked rice parcel.", ListingCategory.Meals, "1200", "540", "1.60"),
            new Item("Devilled Chicken Box", "Spicy devilled chicken with fried rice.", ListingCategory.Meals, "1100", "480", "1.50"),
            new Item("Fish Ambul Thiyal Pack", "Sour fish curry with red rice.", ListingCategory.Meals, "1350", "600", "1.80"),
            new Item("String Hopper Bundle", "Twenty string hoppers with dhal and sambol.", ListingCategory.Meals, "600", "250", "1.00"),
            new Item("Egg Hopper Set", "Six egg hoppers, made to order earlier tonight.", ListingCategory.Meals, "540", "230", "0.90"),
            new Item("Milk Rice & Lunu Miris", "Kiribath squares with onion sambol.", ListingCategory.Meals, "480", "200", "0.80"),
            new Item("Short Eats Combo (12)", "Rolls, cutlets, patties and vadai.", ListingCategory.Bakery, "900", "400", "1.30"),
            new Item("Fish Bun Half Dozen", "Classic maalu paan, baked this morning.", ListingCategory.Bakery, "420", "180", "0.70"),
            new Item("Seeni Sambol Bun Pack", "Sweet onion sambol buns, six per pack.", ListingCategory.Bakery, "450", "190", "0.70"),
            new Item("Butter Cake Slices (4)", "Sri Lankan butter cake, cut fresh.", ListingCategory.Desserts, "520", "220", "0.60"),
            new Item("Watalappan Cups (3)", "Jaggery and coconut custard.", ListingCategory.Desserts, "600", "270", "0.60"),
            new Item("Curd & Treacle Set", "Buffalo curd with kithul treacle.", ListingCategory.Desserts, "700", "310", "0.80"),
            new Item("Chocolate Eclair Box", "Six eclairs from the display counter.", ListingCategory.Desserts, "780", "340", "0.70"),
            new Item("Pol Roti Stack (6)", "Coconut roti, still warm.", ListingCategory.Bakery, "380", "160", "0.60"),
            new Item("Vegetable Roti Pack (6)", "Potato and leek filled roti.", ListingCategory.Bakery, "540", "230", "0.80"),
            new Item("Mixed Fruit Box", "Papaya, pineapple and banana, ripe today.", ListingCategory.Produce, "650", "270", "1.10"),
            new Item("Leafy Greens Bundle", "Gotukola, mukunuwenna and spinach.", ListingCategory.Produce, "400", "170", "0.90"),
            new Item("Root Vegetable Crate", "Manioc, sweet potato and yams.", ListingCategory.Produce, "820", "350", "1.40"),
            new Item("Bakery Essentials Basket", "Bread, buns and rusks nearing end of day.", ListingCategory.Groceries, "560", "240", "0.90"),
            new Item("Dairy Pack", "Yoghurt, milk and butter close to date.", ListingCategory.Groceries, "980", "430", "1.20"),
            new Item("Iced Coffee Flasks (2)", "Cold brew from today's batch.", ListingCategory.Drinks, "600", "260", "0.50"),
            new Item("King Coconut Crate (6)", "Thambili, chilled and ready.", ListingCategory.Drinks, "540", "230", "0.70"),
            new Item("Fresh Lime Juice Bottles (4)", "No added preservatives, drink today.", ListingCategory.Drinks, "480", "210", "0.50"));

    /** Spread expiry across the day so the "expiring soon" sort has something to do. */
    private static final int[] EXPIRY_HOURS = {3, 5, 8, 10, 14, 20, 26, 32, 40, 48};
    private static final int[] QUANTITIES = {2, 3, 4, 5, 6, 8, 10, 12, 4, 6};

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String firstOwnerEmail = ownerEmail(SHOPS.get(0));
        if (userRepository.existsByEmail(firstOwnerEmail)) {
            log.info("Colombo demo data already present; skipping.");
            return;
        }

        District colombo = districtRepository.findByName("Colombo").orElse(null);
        if (colombo == null) {
            log.warn("Colombo district not found — is LocationSeeder running? Skipping demo seed.");
            return;
        }
        Map<String, City> citiesByName = cityRepository.findByDistrictId(colombo.getId()).stream()
                .collect(Collectors.toMap(City::getName, Function.identity()));

        log.info("Seeding Colombo demo data...");
        String hashed = passwordEncoder.encode(DEMO_PASSWORD);

        List<String[]> ownerRows = new ArrayList<>();
        int shopIndex = 0;
        int listingCount = 0;

        for (Shop shop : SHOPS) {
            City city = citiesByName.get(shop.city());
            if (city == null) {
                log.warn("City '{}' missing from the Colombo seed; skipping that shop.", shop.city());
                continue;
            }

            User owner = userRepository.save(User.builder()
                    .email(ownerEmail(shop))
                    .passwordHash(hashed)
                    .role(UserRole.MERCHANT_USER)
                    .name(shop.restaurant() + " Owner")
                    .status(UserStatus.ACTIVE)
                    .build());

            Restaurant restaurant = restaurantRepository.save(Restaurant.builder()
                    .ownerId(owner.getId())
                    .name(shop.restaurant())
                    .address(shop.street())
                    .cityId(city.getId())
                    .imageUrl("https://picsum.photos/seed/shop" + owner.getId() + "/800/600")
                    .rating(new BigDecimal("4.%d".formatted(shopIndex % 10)))
                    .description(shop.about())
                    .build());

            listingCount += seedListings(restaurant, shopIndex);
            ownerRows.add(new String[]{shop.city(), ownerEmail(shop), shop.restaurant()});
            shopIndex++;
        }

        List<String[]> customerRows = List.of(
                createCustomer("customer@resqeats.test", "Nimal Perera", citiesByName.get("Colombo")),
                createCustomer("customer.nugegoda@resqeats.test", "Sanduni Silva", citiesByName.get("Nugegoda")));

        log.info("Seeded {} shops and {} listings across Colombo district.", ownerRows.size(), listingCount);
        writeCredentialsFile(ownerRows, customerRows);
    }

    /** Ten listings per shop, taken from a rotating window so no two menus match. */
    private int seedListings(Restaurant restaurant, int shopIndex) {
        Instant now = Instant.now();
        for (int i = 0; i < LISTINGS_PER_SHOP; i++) {
            Item item = MENU.get((shopIndex * 3 + i) % MENU.size());
            listingRepository.save(FoodListing.builder()
                    .restaurantId(restaurant.getId())
                    .title(item.title())
                    .description(item.about())
                    .category(item.category())
                    .imageUrl("https://picsum.photos/seed/item" + Math.abs(item.title().hashCode()) + "/600/400")
                    .originalPrice(new BigDecimal(item.original()))
                    .discountedPrice(new BigDecimal(item.discounted()))
                    .quantityAvailable(QUANTITIES[i])
                    .expiresAt(now.plus(Duration.ofHours(EXPIRY_HOURS[i])))
                    .co2SavedKg(new BigDecimal(item.co2()))
                    .status(ListingStatus.active)
                    .build());
        }
        return LISTINGS_PER_SHOP;
    }

    private String[] createCustomer(String email, String name, City city) {
        userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(DEMO_PASSWORD))
                .role(UserRole.CUSTOMER_USER)
                .name(name)
                .cityId(city != null ? city.getId() : null)
                .status(UserStatus.ACTIVE)
                .build());
        return new String[]{city != null ? city.getName() : "-", email, name};
    }

    private String ownerEmail(Shop shop) {
        return "owner." + shop.slug() + "@resqeats.test";
    }

    /**
     * BCrypt hashes are one-way, so the only record of these logins is what we
     * write here at creation time.
     */
    private void writeCredentialsFile(List<String[]> owners, List<String[]> customers) {
        // ASCII only: this file is opened in Notepad, and a UTF-8 dash without a
        // BOM renders as mojibake there and in Windows PowerShell.
        StringBuilder out = new StringBuilder();
        out.append("ResQeats - development seed credentials\n")
                .append("Generated ").append(ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME))
                .append("\n\n")
                .append("Profile   : dev\n")
                .append("Password  : ").append(DEMO_PASSWORD).append("   (same for every account below)\n")
                .append("Login     : POST /api/v1/auth/login  { \"email\": \"...\", \"password\": \"")
                .append(DEMO_PASSWORD).append("\" }\n\n");

        out.append("RESTAURANT OWNERS - Colombo district, one per city, ")
                .append(LISTINGS_PER_SHOP).append(" listings each\n");
        appendTable(out, "City", "Email", "Restaurant", owners);

        out.append("\nCUSTOMERS\n");
        appendTable(out, "Home city", "Email", "Name", customers);

        out.append("\nRegenerated whenever the demo data is seeded into an empty database.\n");

        Path path = Paths.get(CREDENTIALS_FILE).toAbsolutePath();
        try {
            Files.writeString(path, out.toString(), StandardCharsets.UTF_8);
            log.info("Seed credentials written to {}", path);
        } catch (IOException e) {
            // Not worth failing startup over — the accounts exist either way.
            log.warn("Could not write {} ({}). Password for all seeded accounts is '{}'.",
                    path, e.getMessage(), DEMO_PASSWORD);
        }
    }

    private void appendTable(StringBuilder out, String h1, String h2, String h3, List<String[]> rows) {
        int w1 = width(h1, rows, 0);
        int w2 = width(h2, rows, 1);
        String format = "  %-" + w1 + "s  %-" + w2 + "s  %s%n";

        out.append(String.format(format, h1, h2, h3));
        out.append("  ").append("-".repeat(w1)).append("  ").append("-".repeat(w2)).append("  ")
                .append("-".repeat(Math.max(h3.length(), 20))).append("\n");
        for (String[] row : rows) {
            out.append(String.format(format, row[0], row[1], row[2]));
        }
    }

    private int width(String header, List<String[]> rows, int column) {
        return rows.stream().mapToInt(r -> r[column].length()).max().orElse(0) > header.length()
                ? rows.stream().mapToInt(r -> r[column].length()).max().orElse(header.length())
                : header.length();
    }
}
