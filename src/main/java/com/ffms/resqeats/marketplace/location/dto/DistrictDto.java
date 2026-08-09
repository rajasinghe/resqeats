package com.ffms.resqeats.marketplace.location.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * A district with its cities, as returned by {@code GET /locations}:
 * <pre>{ "id": "1", "district": "Kalutara", "cities": [ { "id": "1", "name": "Beruwala" } ] }</pre>
 *
 * <p>IDs are strings, matching the spec's rule that the frontend treats all IDs
 * as opaque and never parses them.</p>
 */
@Data
@Builder
public class DistrictDto {
    private String id;
    private String district;
    private List<CityDto> cities;
}
