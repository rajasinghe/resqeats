package com.ffms.resqeats.marketplace.location;

import com.ffms.resqeats.marketplace.listing.ListingService;
import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.listing.enums.ListingCategory;
import com.ffms.resqeats.marketplace.listing.enums.ListingStatus;
import com.ffms.resqeats.marketplace.listing.repository.FoodListingRepository;
import com.ffms.resqeats.marketplace.location.dto.DistrictDto;
import com.ffms.resqeats.marketplace.location.entity.City;
import com.ffms.resqeats.marketplace.location.repository.CityRepository;
import com.ffms.resqeats.marketplace.location.repository.DistrictRepository;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
import com.ffms.resqeats.marketplace.web.ApiException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Covers the district/city reference data and the area scoping it enables.
 */
@SpringBootTest
@ActiveProfiles("test")
class LocationTest {

    @Autowired LocationService locationService;
    @Autowired DistrictRepository districtRepository;
    @Autowired CityRepository cityRepository;
    @Autowired RestaurantRepository restaurantRepository;
    @Autowired FoodListingRepository listingRepository;
    @Autowired ListingService listingService;

    private City beruwala;
    private City kandyTown;

    @BeforeEach
    void resolveCities() {
        beruwala = cityRepository.findAll().stream()
                .filter(c -> c.getName().equals("Beruwala")).findFirst().orElseThrow();
        kandyTown = cityRepository.findAll().stream()
                .filter(c -> c.getName().equals("Kandy")).findFirst().orElseThrow();
    }

    @Nested
    @DisplayName("Reference data")
    class Seed {

        @Test
        @DisplayName("all 25 districts are seeded")
        void allDistricts() {
            assertThat(districtRepository.count()).isEqualTo(25);
        }

        @Test
        @DisplayName("every district has at least one city")
        void everyDistrictHasCities() {
            districtRepository.findAll().forEach(d ->
                    assertThat(cityRepository.existsByDistrictId(d.getId()))
                            .as("district %s has cities", d.getName())
                            .isTrue());
        }

        @Test
        @DisplayName("GET /locations shape: districts A-Z with nested cities")
        void listAllShape() {
            List<DistrictDto> all = locationService.listAll();

            assertThat(all).hasSize(25);
            assertThat(all.get(0).getDistrict()).isEqualTo("Ampara"); // alphabetically first

            DistrictDto kalutara = all.stream()
                    .filter(d -> d.getDistrict().equals("Kalutara")).findFirst().orElseThrow();
            assertThat(kalutara.getId()).isNotBlank();
            assertThat(kalutara.getCities()).extracting("name").contains("Beruwala", "Maggona");
        }
    }

    @Nested
    @DisplayName("City validation on signup")
    class Validation {

        @Test
        @DisplayName("resolves a valid city")
        void resolvesCity() {
            assertThat(locationService.requireCity(beruwala.getId(), null, "restaurant.cityId"))
                    .isEqualTo(beruwala.getId());
            assertThat(locationService.locationOf(beruwala.getId()).getCity()).isEqualTo("Beruwala");
        }

        @Test
        @DisplayName("accepts a matching district cross-check")
        void acceptsMatchingDistrict() {
            assertThat(locationService.requireCity(
                    beruwala.getId(), beruwala.getDistrictId(), "restaurant.cityId")).isNotNull();
        }

        @Test
        @DisplayName("rejects a city that is not in the given district")
        void rejectsMismatch() {
            assertThatThrownBy(() -> locationService.requireCity(
                    beruwala.getId(), kandyTown.getDistrictId(), "restaurant.cityId"))
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining("does not belong");
        }

        @Test
        @DisplayName("rejects null and unknown ids")
        void rejectsBadIds() {
            assertThatThrownBy(() -> locationService.requireCity(null, null, "restaurant.cityId"))
                    .isInstanceOf(ApiException.class);
            assertThatThrownBy(() -> locationService.requireCity(999_999L, null, "restaurant.cityId"))
                    .isInstanceOf(ApiException.class);
        }
    }

    @Nested
    @DisplayName("Area scoping — listing inherits its restaurant's city")
    class AreaScoping {

        private Long beruwalaListingId;

        @BeforeEach
        void seedListings() {
            listingRepository.deleteAll();

            Long beruwalaRestaurant = saveRestaurant("Beruwala Bites", beruwala.getId());
            Long kandyRestaurant = saveRestaurant("Kandy Kitchen", kandyTown.getId());

            beruwalaListingId = saveListing(beruwalaRestaurant, "Coastal Curry Box");
            saveListing(kandyRestaurant, "Hill Country Box");
        }

        private Long saveRestaurant(String name, Long cityId) {
            return restaurantRepository.save(Restaurant.builder()
                    .ownerId(999_300L + cityId)
                    .name(name)
                    .address("1 Test Road")
                    .cityId(cityId)
                    .rating(BigDecimal.ZERO)
                    .description("")
                    .build()).getId();
        }

        private Long saveListing(Long restaurantId, String title) {
            return listingRepository.save(FoodListing.builder()
                    .restaurantId(restaurantId)
                    .title(title)
                    .description(title)
                    .category(ListingCategory.Meals)
                    .originalPrice(new BigDecimal("1000.00"))
                    .discountedPrice(new BigDecimal("400.00"))
                    .quantityAvailable(5)
                    .expiresAt(Instant.now().plus(12, ChronoUnit.HOURS))
                    .co2SavedKg(new BigDecimal("1.00"))
                    .status(ListingStatus.active)
                    .build()).getId();
        }

        @Test
        @DisplayName("cityId returns only that city's listings")
        void filtersByCity() {
            var result = listingService.browse(null, beruwala.getId(), null, null, null, null, 1, 20);

            assertThat(result.getData()).extracting("title").containsExactly("Coastal Curry Box");
            assertThat(result.getPagination().getTotal()).isEqualTo(1);
        }

        @Test
        @DisplayName("districtId widens to every city in the district")
        void filtersByDistrict() {
            var kalutara = listingService.browse(beruwala.getDistrictId(), null, null, null, null, null, 1, 20);
            assertThat(kalutara.getData()).extracting("title").containsExactly("Coastal Curry Box");

            var kandy = listingService.browse(kandyTown.getDistrictId(), null, null, null, null, null, 1, 20);
            assertThat(kandy.getData()).extracting("title").containsExactly("Hill Country Box");
        }

        @Test
        @DisplayName("no location params returns everything — the filter is optional")
        void locationOptional() {
            assertThat(listingService.browse(null, null, null, null, null, null, 1, 20).getData())
                    .hasSize(2);
        }

        @Test
        @DisplayName("the listing's restaurant carries the resolved location")
        void restaurantCarriesLocation() {
            var dto = listingService.getById(beruwalaListingId);

            assertThat(dto.getRestaurant()).isNotNull();

            var location = dto.getRestaurant().getLocation();
            assertThat(location).isNotNull();
            assertThat(location.getCityId()).isEqualTo(String.valueOf(beruwala.getId()));
            assertThat(location.getCity()).isEqualTo("Beruwala");
            // Flat and fully resolved, so the frontend can render "Beruwala,
            // Kalutara" and pre-select both dropdowns with no second lookup.
            assertThat(location.getDistrict()).isEqualTo("Kalutara");
            assertThat(location.getDistrictId()).isEqualTo(String.valueOf(beruwala.getDistrictId()));
        }
    }
}
