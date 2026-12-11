package com.safesense.repository;

import com.safesense.model.Corridor;
import com.safesense.model.Enums.CorridorStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CorridorRepository extends JpaRepository<Corridor, Long> {

    List<Corridor> findAllByOrderByCurrentScoreAsc();

    List<Corridor> findByStatusNot(CorridorStatus status);

    long countByStatusNot(CorridorStatus status);
}
