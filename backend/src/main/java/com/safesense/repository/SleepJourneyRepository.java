package com.safesense.repository;

import com.safesense.model.Enums.JourneyStatus;
import com.safesense.model.SleepJourney;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SleepJourneyRepository extends JpaRepository<SleepJourney, Long> {

    Optional<SleepJourney> findByIdAndUserId(Long id, Long userId);

    List<SleepJourney> findByUserIdAndStatus(Long userId, JourneyStatus status);

    Optional<SleepJourney> findFirstByUserIdOrderByStartedAtDesc(Long userId);

    @Query("select j from SleepJourney j join fetch j.user where j.status = :status")
    List<SleepJourney> findByStatusWithUser(@Param("status") JourneyStatus status);

    long countByStatus(JourneyStatus status);
}
