package com.safesense.repository;

import com.safesense.model.LocationPoint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LocationPointRepository extends JpaRepository<LocationPoint, Long> {

    List<LocationPoint> findBySessionIdOrderByRecordedAtDesc(Long sessionId, Pageable pageable);
}
