package com.ffms.resqeats.marketplace.location;

import com.ffms.resqeats.marketplace.location.dto.CityDto;
import com.ffms.resqeats.marketplace.location.dto.DistrictDto;
import com.ffms.resqeats.marketplace.location.dto.LocationDto;
import com.ffms.resqeats.marketplace.location.entity.City;
import com.ffms.resqeats.marketplace.location.entity.District;
import com.ffms.resqeats.marketplace.location.repository.CityRepository;
import com.ffms.resqeats.marketplace.location.repository.DistrictRepository;
import com.ffms.resqeats.marketplace.web.ApiException;
import com.ffms.resqeats.marketplace.web.dto.ErrorEnvelope.FieldDetail;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Districts and cities for Sri Lanka.
 *
 * <p>This is fixed reference data — 25 districts and a couple of hundred towns
 * that do not change while the application runs. It is therefore loaded once
 * and served from memory. That matters beyond the {@code /locations} endpoint:
 * every restaurant in a browse page renders its location, and resolving that
 * through lazy {@code city → district} associations meant a pair of extra
 * queries per restaurant. Now it is a map lookup.</p>
 *
 * <p>The cache is built on first use rather than at startup, because
 * {@code LocationSeeder} has to have run first. If you ever add cities while
 * the app is running, call {@link #reload()}.</p>
 */
@Service
@RequiredArgsConstructor
public class LocationService {

    private final DistrictRepository districtRepository;
    private final CityRepository cityRepository;

    /** Immutable snapshot, published as one field so readers never see it half-built. */
    private record Snapshot(List<DistrictDto> districts, Map<Long, LocationDto> byCityId) { }

    private volatile Snapshot snapshot;

    private Snapshot snapshot() {
        Snapshot current = snapshot;
        if (current == null) {
            synchronized (this) {
                current = snapshot;
                if (current == null) {
                    current = load();
                    snapshot = current;
                }
            }
        }
        return current;
    }

    @Transactional(readOnly = true)
    protected Snapshot load() {
        Map<Long, String> districtNames = new LinkedHashMap<>();
        for (District district : districtRepository.findAllByOrderByNameAsc()) {
            districtNames.put(district.getId(), district.getName());
        }

        Map<Long, List<CityDto>> citiesByDistrict = new LinkedHashMap<>();
        Map<Long, LocationDto> byCityId = new LinkedHashMap<>();

        for (City city : cityRepository.findAllByOrderByDistrictIdAscNameAsc()) {
            citiesByDistrict
                    .computeIfAbsent(city.getDistrictId(), d -> new ArrayList<>())
                    .add(CityDto.builder()
                            .id(String.valueOf(city.getId()))
                            .name(city.getName())
                            .build());

            byCityId.put(city.getId(), LocationDto.builder()
                    .cityId(String.valueOf(city.getId()))
                    .city(city.getName())
                    .districtId(String.valueOf(city.getDistrictId()))
                    .district(districtNames.get(city.getDistrictId()))
                    .build());
        }

        List<DistrictDto> districts = new ArrayList<>();
        districtNames.forEach((id, name) -> districts.add(DistrictDto.builder()
                .id(String.valueOf(id))
                .district(name)
                .cities(List.copyOf(citiesByDistrict.getOrDefault(id, List.of())))
                .build()));

        return new Snapshot(List.copyOf(districts), Map.copyOf(byCityId));
    }

    /** Drop the cache; the next read reloads from the database. */
    public void reload() {
        snapshot = null;
    }

    /** Every district with its cities nested — districts A→Z, cities A→Z within each. */
    public List<DistrictDto> listAll() {
        return snapshot().districts();
    }

    /** The resolved place for a city, or null when there is none set. */
    public LocationDto locationOf(Long cityId) {
        return cityId == null ? null : snapshot().byCityId().get(cityId);
    }

    /**
     * Validate a city selection from a signup or profile update.
     *
     * @param cityId     required; the city being selected
     * @param districtId optional cross-check — when supplied it must be the city's
     *                   own district, which catches a frontend that sent a stale
     *                   district after the user changed their city
     * @param fieldPath  field name to report validation errors against
     * @return the validated city id
     */
    public Long requireCity(Long cityId, Long districtId, String fieldPath) {
        if (cityId == null) {
            throw ApiException.validation("A location is required.",
                    List.of(FieldDetail.builder().field(fieldPath).issue("required").build()));
        }
        LocationDto location = locationOf(cityId);
        if (location == null) {
            throw ApiException.validation("Unknown city.",
                    List.of(FieldDetail.builder().field(fieldPath).issue("not found").build()));
        }
        if (districtId != null && !String.valueOf(districtId).equals(location.getDistrictId())) {
            throw ApiException.validation("The selected city does not belong to that district.",
                    List.of(FieldDetail.builder().field(fieldPath).issue("city/district mismatch").build()));
        }
        return cityId;
    }
}
