package com.ffms.resqeats.marketplace.location.dto;

import lombok.Builder;
import lombok.Data;

/**
 * A city as listed under its district in {@code GET /locations}.
 *
 * <p>Only id and name: the enclosing {@link DistrictDto} already names the
 * district, so carrying it on every city would just be repetition the frontend
 * has to ignore. When a city needs to stand on its own — a restaurant's or
 * customer's place — {@link LocationDto} is used instead.</p>
 */
@Data
@Builder
public class CityDto {
    private String id;
    private String name;
}
