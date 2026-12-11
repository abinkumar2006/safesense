package com.safesense.repository;

import com.safesense.model.SafetyScoreSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SafetyScoreSnapshotRepository extends JpaRepository<SafetyScoreSnapshot, Long> {

    List<SafetyScoreSnapshot> findByLabelInOrderByComputedAtAsc(Collection<String> labels);
}
