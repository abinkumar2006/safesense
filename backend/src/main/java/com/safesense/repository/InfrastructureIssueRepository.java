package com.safesense.repository;

import com.safesense.model.Enums.IssueStatus;
import com.safesense.model.InfrastructureIssue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface InfrastructureIssueRepository extends JpaRepository<InfrastructureIssue, Long> {

    @Query("select i from InfrastructureIssue i where i.lat between :minLat and :maxLat and i.lng between :minLng and :maxLng")
    List<InfrastructureIssue> findInBox(@Param("minLat") double minLat, @Param("minLng") double minLng,
                                        @Param("maxLat") double maxLat, @Param("maxLng") double maxLng);

    List<InfrastructureIssue> findByCorridorIdAndStatus(Long corridorId, IssueStatus status);

    long countByStatus(IssueStatus status);
}
