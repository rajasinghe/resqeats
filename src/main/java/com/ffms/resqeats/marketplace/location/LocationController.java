package com.ffms.resqeats.marketplace.location;

import com.ffms.resqeats.marketplace.location.dto.DistrictDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Location reference data.
 *
 * <p>Public: the signup form needs the district/city picker before anyone has a
 * token.</p>
 */
@RestController
@RequestMapping("/locations")
@RequiredArgsConstructor
@Tag(name = "Locations", description = "Sri Lankan districts and cities")
public class LocationController {

    private final LocationService locationService;

    @GetMapping
    @Operation(summary = "All districts with their cities")
    public ResponseEntity<List<DistrictDto>> all() {
        return ResponseEntity.ok(locationService.listAll());
    }
}
