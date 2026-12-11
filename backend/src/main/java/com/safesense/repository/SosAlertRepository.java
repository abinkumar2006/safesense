package com.safesense.repository;

import com.safesense.model.Enums.SosStatus;
import com.safesense.model.SosAlert;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SosAlertRepository extends JpaRepository<SosAlert, Long> {

    List<SosAlert> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<SosAlert> findFirstByUserIdAndStatusOrderByCreatedAtDesc(Long userId, SosStatus status);

    Optional<SosAlert> findByIdAndUserId(Long id, Long userId);

    long countByStatus(SosStatus status);
}
