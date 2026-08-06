package com.ffms.resqeats.marketplace.user;

import com.ffms.resqeats.marketplace.restaurant.entity.Restaurant;
import com.ffms.resqeats.marketplace.restaurant.repository.RestaurantRepository;
import com.ffms.resqeats.marketplace.user.dto.PublicUserDto;
import com.ffms.resqeats.user.entity.User;
import com.ffms.resqeats.user.enums.UserRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Builds the spec's public User object (§4.1). For owners, resolves the
 * associated restaurant id (derived via ownership rather than stored on User).
 */
@Component
@RequiredArgsConstructor
public class UserMapper {

    private final RestaurantRepository restaurantRepository;

    public PublicUserDto toPublicUser(User user) {
        String restaurantId = null;
        if (user.getRole() == UserRole.MERCHANT_USER) {
            restaurantId = restaurantRepository.findByOwnerId(user.getId())
                    .map(Restaurant::getId)
                    .map(String::valueOf)
                    .orElse(null);
        }
        return PublicUserDto.builder()
                .id(String.valueOf(user.getId()))
                .name(user.getFullName())
                .email(user.getEmail())
                .role(SpecRole.fromUserRole(user.getRole()))
                .avatarUrl(user.getProfileImageUrl())
                .restaurantId(restaurantId)
                .createdAt(user.getCreatedAt() != null
                        ? user.getCreatedAt().toInstant(java.time.ZoneOffset.UTC) : null)
                .build();
    }
}
