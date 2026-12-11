package com.safesense.model;

import com.safesense.model.Enums.JourneyStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Sleep Protection Mode journey. A server-side watchdog issues periodic check-ins and raises SOS
 * when there is no response in time, and each location update is checked for route deviation.
 */
@Entity
@Table(name = "sleep_journey", indexes = {
        @Index(name = "idx_journey_user", columnList = "user_id"),
        @Index(name = "idx_journey_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class SleepJourney {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private JourneyStatus status = JourneyStatus.ACTIVE;

    private double originLat;
    private double originLng;
    private double destLat;
    private double destLng;

    @Column(length = 200)
    private String destName;

    /** Expected route as JSON [[lat,lng],...] used for the deviation check. */
    @Column(length = 100000)
    private String routeJson;

    @Column(nullable = false)
    private Instant expectedArrival;

    private int checkInIntervalSec;
    private int responseTimeoutSec;
    private int deviationThresholdM;

    private Instant lastCheckInAt;
    /** Set when a check-in prompt was issued and is still waiting for an answer. */
    private Instant pendingCheckSince;

    private Double lastLat;
    private Double lastLng;
    private Instant lastLocationAt;
    private Double lastDeviationM;

    private Long shareSessionId;

    @Column(length = 64)
    private String shareToken;

    private Long sosAlertId;

    @Column(length = 300)
    private String alertReason;

    @Column(nullable = false)
    private Instant startedAt = Instant.now();

    private Instant endedAt;
}
