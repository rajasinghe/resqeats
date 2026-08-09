package com.ffms.resqeats.marketplace.location.dto;

import lombok.Builder;
import lombok.Data;

/**
 * A fully resolved place — the {@code location} on a restaurant or customer.
 *
 * <p>Flat and self-describing, so the frontend can render "Beruwala, Kalutara"
 * and pre-select both signup dropdowns without a second lookup. Named
 * {@code cityId}/{@code city} rather than {@code id}/{@code name} because at
 * this level "id" alone is ambiguous.</p>
 */
@Data
@Builder
public class LocationDto {
    private String cityId;
    private String city;
    private String districtId;
    private String district;
}
