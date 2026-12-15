package com.safesense.repository;

import com.safesense.model.Enums.SharePurpose;
import com.safesense.model.LocationShareSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface LocationShareSessionRepository extends JpaRepository<LocationShareSession, Long> {

    @Query("select s from LocationShareSession s join fetch s.user where s.token = :token")
    Optional<LocationShareSession> findByTokenWithUser(@Param("token") String token);

    Optional<LocationShareSession> findByIdAndUserId(Long id, Long userId);

    List<LocationShareSession> findByUserIdAndActiveTrueOrderByStartedAtDesc(Long userId);

    List<LocationShareSession> findByUserIdAndPurposeAndActiveTrue(Long userId, SharePurpose purpose);

    List<LocationShareSession> findByActiveTrueAndExpiresAtBefore(Instant instant);

    long countByActiveTrueAndExpiresAtAfter(Instant instant);
}
