package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Historical safety incident (e.g. from police records). */
@Entity
@Table(name = "incident_record", indexes = {
        @Index(name = "idx_incident_latlng", columnList = "lat,lng"),
        @Index(name = "idx_incident_occurred", columnList = "occurred_at")
})
@Getter
@Setter
@NoArgsConstructor
public class IncidentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** THEFT, HARASSMENT, ROBBERY, ASSAULT, ACCIDENT, CHAIN_SNATCHING ... */
    @Column(nullable = false, length = 40)
    private String type;

    /** 1 (minor) - 5 (severe). */
    private int severity;

    @Column(name = "lat", nullable = false)
    private double lat;

    @Column(name = "lng", nullable = false)
    private double lng;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(length = 300)
    private String description;
}
