package com.ffms.resqeats.marketplace.location.repository;

import com.ffms.resqeats.marketplace.location.entity.City;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CityRepository extends JpaRepository<City, Long> {

    /** Every city, ordered so the response groups cleanly by district. */
    List<City> findAllByOrderByDistrictIdAscNameAsc();

    boolean existsByDistrictId(Long districtId);

    List<City> findByDistrictId(Long districtId);
}
