package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Before/after safety score for an intervention. This is how SAFE SENSE proves a fix improved safety,
 * rather than only that a ticket was closed.
 */
@Entity
@Table(name = "impact_measurement", indexes = @Index(name = "idx_impact_measured", columnList = "measured_at"))
@Getter
@Setter
@NoArgsConstructor
public class ImpactMeasurement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long corridorId;
    private Long reportId;

    @Column(nullable = false, length = 160)
    private String title;

    private double lat;
    private double lng;

    private int beforeScore;
    private int afterScore;

    /** Hour of day (0-23) at which both scores are computed, so they are comparable. */
    @Column(name = "score_hour")
    private int scoreHour;

    @Column(length = 500)
    private String intervention;

    @Column(length = 300)
    private String beforeHeadline;

    @Column(length = 300)
    private String afterHeadline;

    @Column(name = "measured_at", nullable = false)
    private Instant measuredAt = Instant.now();
}
