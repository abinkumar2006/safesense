package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A stored score at a place and time, used for trend charts (e.g. a corridor's score over weeks). */
@Entity
@Table(name = "safety_score_snapshot", indexes = {
        @Index(name = "idx_snapshot_label", columnList = "label"),
        @Index(name = "idx_snapshot_computed", columnList = "computed_at")
})
@Getter
@Setter
@NoArgsConstructor
public class SafetyScoreSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Grouping key, e.g. "corridor:3". */
    @Column(name = "label", nullable = false, length = 80)
    private String label;

    private double lat;
    private double lng;
    private int score;

    @Column(name = "score_hour")
    private int scoreHour;

    @Column(name = "computed_at", nullable = false)
    private Instant computedAt = Instant.now();

    public SafetyScoreSnapshot(String label, double lat, double lng, int score, int scoreHour, Instant computedAt) {
        this.label = label;
        this.lat = lat;
        this.lng = lng;
        this.score = score;
        this.scoreHour = scoreHour;
        this.computedAt = computedAt;
    }
}
