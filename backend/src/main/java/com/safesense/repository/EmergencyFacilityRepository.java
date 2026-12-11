package com.safesense.repository;

import com.safesense.model.EmergencyFacility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface EmergencyFacilityRepository extends JpaRepository<EmergencyFacility, Long> {

    String HAVERSINE_M = "(6371000 * 2 * ASIN(SQRT(POWER(SIN(RADIANS(f.lat - :lat) / 2), 2) "
            + "+ COS(RADIANS(:lat)) * COS(RADIANS(f.lat)) * POWER(SIN(RADIANS(f.lng - :lng) / 2), 2))))";

    @Query("select f from EmergencyFacility f where f.lat between :minLat and :maxLat and f.lng between :minLng and :maxLng")
    List<EmergencyFacility> findInBox(@Param("minLat") double minLat, @Param("minLng") double minLng,
                                      @Param("maxLat") double maxLat, @Param("maxLng") double maxLng);

    /** Nearest facilities: bounding-box prefilter, ordered by Haversine distance in plain SQL. */
    @Query(value = "SELECT f.id FROM emergency_facility f "
            + "WHERE f.lat BETWEEN :minLat AND :maxLat AND f.lng BETWEEN :minLng AND :maxLng "
            + "ORDER BY " + HAVERSINE_M + " LIMIT :lim", nativeQuery = true)
    List<Long> findNearestIds(@Param("lat") double lat, @Param("lng") double lng,
                              @Param("minLat") double minLat, @Param("minLng") double minLng,
                              @Param("maxLat") double maxLat, @Param("maxLng") double maxLng,
                              @Param("lim") int limit);

    /** Same as {@link #findNearestIds} filtered by facility type (POLICE, HOSPITAL, FIRE). */
    @Query(value = "SELECT f.id FROM emergency_facility f "
            + "WHERE f.type = :type AND f.lat BETWEEN :minLat AND :maxLat AND f.lng BETWEEN :minLng AND :maxLng "
            + "ORDER BY " + HAVERSINE_M + " LIMIT :lim", nativeQuery = true)
    List<Long> findNearestIdsByType(@Param("lat") double lat, @Param("lng") double lng, @Param("type") String type,
                                    @Param("minLat") double minLat, @Param("minLng") double minLng,
                                    @Param("maxLat") double maxLat, @Param("maxLng") double maxLng,
                                    @Param("lim") int limit);
}
