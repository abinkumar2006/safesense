package com.safesense.repository;

import com.safesense.model.CrowdActivityZone;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CrowdActivityZoneRepository extends JpaRepository<CrowdActivityZone, Long> {

    @Query("select z from CrowdActivityZone z where z.lat between :minLat and :maxLat and z.lng between :minLng and :maxLng")
    List<CrowdActivityZone> findInBox(@Param("minLat") double minLat, @Param("minLng") double minLng,
                                      @Param("maxLat") double maxLat, @Param("maxLng") double maxLng);
}
