package com.safesense.model;

import com.safesense.model.Enums.IssueStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Road / civic infrastructure defect (pothole, broken footpath, open drain ...). */
@Entity
@Table(name = "infrastructure_issue", indexes = {
        @Index(name = "idx_infra_latlng", columnList = "lat,lng"),
        @Index(name = "idx_infra_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class InfrastructureIssue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String type;

    private int severity;

    @Column(name = "lat", nullable = false)
    private double lat;

    @Column(name = "lng", nullable = false)
    private double lng;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private IssueStatus status = IssueStatus.OPEN;

    private Long corridorId;

    @Column(length = 300)
    private String description;

    @Column(nullable = false)
    private Instant reportedAt = Instant.now();

    private Instant resolvedAt;
}
