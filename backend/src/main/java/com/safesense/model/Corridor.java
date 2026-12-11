package com.safesense.model;

import com.safesense.model.Enums.CorridorStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A stretch where faulty lights, reports and incidents cluster - a candidate for intervention. */
@Entity
@Table(name = "corridor", indexes = @Index(name = "idx_corridor_status", columnList = "status"))
@Getter
@Setter
@NoArgsConstructor
public class Corridor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 120)
    private String areaName;

    private double startLat;
    private double startLng;
    private double endLat;
    private double endLng;
    private double centerLat;
    private double centerLng;
    private double lengthM;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CorridorStatus status = CorridorStatus.DETECTED;

    @Column(length = 120)
    private String assignedTo;

    @Column(length = 600)
    private String recommendation;

    @Column(length = 600)
    private String summary;

    @Column(length = 600)
    private String note;

    private int faultyLights;
    private int totalLights;
    private int reportCount;
    private int incidentCount;
    private int openInfraIssues;
    /** Crowd activity (0-100) at 22:00. */
    private int nightActivity;
    /** Latest engine score at 22:00 at the corridor centre. */
    private int currentScore;

    @Column(nullable = false)
    private Instant detectedAt = Instant.now();

    private Instant assignedAt;
    private Instant resolvedAt;

    /** Radius used to decide which reports/issues belong to the corridor. */
    public double influenceRadiusM() {
        return Math.max(220, lengthM / 2 + 120);
    }
}
