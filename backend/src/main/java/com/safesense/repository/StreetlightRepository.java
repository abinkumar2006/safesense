package com.safesense.repository;

import com.safesense.model.Enums.LightStatus;
import com.safesense.model.Streetlight;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StreetlightRepository extends JpaRepository<Streetlight, Long> {

    @Query("select s from Streetlight s where s.lat between :minLat and :maxLat and s.lng between :minLng and :maxLng")
    List<Streetlight> findInBox(@Param("minLat") double minLat, @Param("minLng") double minLng,
                                @Param("maxLat") double maxLat, @Param("maxLng") double maxLng);

    List<Streetlight> findByCorridorId(Long corridorId);

    List<Streetlight> findByStatus(LightStatus status);

    long countByStatus(LightStatus status);
}
