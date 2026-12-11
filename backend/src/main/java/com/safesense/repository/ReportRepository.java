package com.safesense.repository;

import com.safesense.model.Report;
import com.safesense.model.ReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface ReportRepository extends JpaRepository<Report, Long>, JpaSpecificationExecutor<Report> {

    /** Bounding-box prefilter; callers refine with the Haversine distance. */
    @Query("select r from Report r where r.lat between :minLat and :maxLat and r.lng between :minLng and :maxLng")
    List<Report> findInBox(@Param("minLat") double minLat, @Param("minLng") double minLng,
                           @Param("maxLat") double maxLat, @Param("maxLng") double maxLng);

    Page<Report> findByReporterIdOrderByCreatedAtDesc(Long reporterId, Pageable pageable);

    List<Report> findByCorridorIdAndStatusNot(Long corridorId, ReportStatus status);

    List<Report> findByStatusNot(ReportStatus status);

    long countByStatusNot(ReportStatus status);

    long countByStatusAndResolvedAtAfter(ReportStatus status, Instant after);

    List<Report> findByCreatedAtAfter(Instant after);

    List<Report> findByStatusAndResolvedAtIsNotNull(ReportStatus status);

    @Query("select distinct r.areaName from Report r where r.areaName is not null order by r.areaName")
    List<String> findDistinctAreaNames();
}
