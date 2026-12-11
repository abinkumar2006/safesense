package com.safesense.model;

import com.safesense.model.Enums.SosStatus;
import com.safesense.model.Enums.SosTrigger;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "sos_alert", indexes = {
        @Index(name = "idx_sos_user", columnList = "user_id"),
        @Index(name = "idx_sos_status", columnList = "status"),
        @Index(name = "idx_sos_created", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class SosAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private double lat;

    @Column(nullable = false)
    private double lng;

    private Double accuracyM;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SosStatus status = SosStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SosTrigger triggerType = SosTrigger.MANUAL;

    @Column(length = 500)
    private String message;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "share_session_id")
    private LocationShareSession shareSession;

    private int notifiedCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    private Instant resolvedAt;
}
