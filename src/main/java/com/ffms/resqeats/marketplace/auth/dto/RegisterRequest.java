package com.ffms.resqeats.marketplace.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Registration payload per BACKEND_SPEC.md §6.1. {@code restaurant} is required
 * only when {@code role = "owner"}.
 */
@Data
public class RegisterRequest {

    @NotBlank(message = "required")
    private String name;

    @NotBlank(message = "required")
    @Email(message = "invalid")
    private String email;

    @NotBlank(message = "required")
    @Size(min = 6, message = "must be at least 6 characters")
    private String password;

    @NotBlank(message = "required")
    private String role;

    /**
     * Optional home city for customers — seeds the default location on their
     * browse filter. Ignored for owners, whose location lives on the restaurant.
     */
    private Long defaultCityId;
    private Long defaultDistrictId;

    private RestaurantInfo restaurant;

    @Data
    public static class RestaurantInfo {
        private String name;
        private String address;
        /** Required: FK → City, chosen from {@code GET /locations}. */
        private Long cityId;
        /** Optional cross-check that the city belongs to the district the user picked. */
        private Long districtId;
    }
}
