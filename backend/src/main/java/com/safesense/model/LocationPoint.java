package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** One breadcrumb of a live-location share (drawn as a trail on the tracking page). */
@Entity
@Table(name = "location_point", indexes = @Index(name = "idx_location_point_session", columnList = "session_id"))
@Getter
@Setter
@NoArgsConstructor
public class LocationPoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private LocationShareSession session;

    @Column(nullable = false)
    private double lat;

    @Column(nullable = false)
    private double lng;

    @Column(nullable = false)
    private Instant recordedAt = Instant.now();

    public LocationPoint(LocationShareSession session, double lat, double lng) {
        this.session = session;
        this.lat = lat;
        this.lng = lng;
    }
}
