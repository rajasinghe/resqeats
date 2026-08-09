package com.ffms.resqeats.marketplace.location.repository;

import com.ffms.resqeats.marketplace.location.entity.District;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DistrictRepository extends JpaRepository<District, Long> {

    List<District> findAllByOrderByNameAsc();

    Optional<District> findByName(String name);
}
