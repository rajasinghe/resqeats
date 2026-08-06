package com.ffms.resqeats.marketplace.restaurant;

import com.ffms.resqeats.marketplace.restaurant.dto.RestaurantDto;
import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import org.springframework.stereotype.Component;

@Component
public class RestaurantMapper {

    public RestaurantDto toDto(Restaurant r) {
        return RestaurantDto.builder()
                .id(String.valueOf(r.getId()))
                .name(r.getName())
                .category(r.getCategory())
                .address(r.getAddress())
                .imageUrl(r.getImageUrl())
                .rating(r.getRating())
                .description(r.getDescription())
                .build();
    }
}
