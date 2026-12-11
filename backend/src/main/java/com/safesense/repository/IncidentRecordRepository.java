package com.safesense.repository;

import com.safesense.model.IncidentRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface IncidentRecordRepository extends JpaRepository<IncidentRecord, Long> {

    @Query("select i from IncidentRecord i where i.lat between :minLat and :maxLat and i.lng between :minLng and :maxLng")
    List<IncidentRecord> findInBox(@Param("minLat") double minLat, @Param("minLng") double minLng,
                                   @Param("maxLat") double maxLat, @Param("maxLng") double maxLng);
}
