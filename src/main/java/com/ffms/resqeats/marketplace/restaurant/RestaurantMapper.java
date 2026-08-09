package com.ffms.resqeats.marketplace.restaurant;

import com.ffms.resqeats.marketplace.location.LocationService;
import com.ffms.resqeats.marketplace.restaurant.dto.RestaurantDto;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RestaurantMapper {

    private final LocationService locationService;

    public RestaurantDto toDto(Restaurant r) {
        return RestaurantDto.builder()
                .id(String.valueOf(r.getId()))
                .name(r.getName())
                .address(r.getAddress())
                // Served from the in-memory reference data: no lazy association to
                // walk, so a page of restaurants costs no extra queries here.
                .location(locationService.locationOf(r.getCityId()))
                .imageUrl(r.getImageUrl())
                .rating(r.getRating())
                .description(r.getDescription())
                .build();
    }
}
