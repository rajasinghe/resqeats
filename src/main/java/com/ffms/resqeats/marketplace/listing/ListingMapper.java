package com.ffms.resqeats.marketplace.listing;

import com.ffms.resqeats.marketplace.listing.dto.ListingDto;
import com.ffms.resqeats.marketplace.listing.entity.FoodListing;
import com.ffms.resqeats.marketplace.restaurant.RestaurantMapper;
import com.ffms.resqeats.marketplace.restaurant.dto.RestaurantDto;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ListingMapper {

    private final RestaurantMapper restaurantMapper;

    /** Owner view: no embedded restaurant (§6.5). */
    public ListingDto toDto(FoodListing l) {
        return base(l).build();
    }

    /** Customer view: with embedded restaurant summary (§6.4). */
    public ListingDto toDtoWithRestaurant(FoodListing l, Restaurant restaurant) {
        RestaurantDto r = restaurant != null ? restaurantMapper.toDto(restaurant) : null;
        return base(l).restaurant(r).build();
    }

    private ListingDto.ListingDtoBuilder base(FoodListing l) {
        return ListingDto.builder()
                .id(String.valueOf(l.getId()))
                .restaurantId(String.valueOf(l.getRestaurantId()))
                .title(l.getTitle())
                .description(l.getDescription())
                .category(l.getCategory())
                .imageUrl(l.getImageUrl())
                .originalPrice(l.getOriginalPrice())
                .discountedPrice(l.getDiscountedPrice())
                .quantityAvailable(l.getQuantityAvailable())
                .expiresAt(l.getExpiresAt())
                .co2SavedKg(l.getCo2SavedKg())
                .status(l.getStatus());
    }
}
