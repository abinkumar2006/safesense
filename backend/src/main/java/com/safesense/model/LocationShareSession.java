package com.safesense.model;

import com.safesense.model.Enums.SharePurpose;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A live-location share. Anyone with the token can open /track/{token} until it stops or expires. */
@Entity
@Table(name = "location_share_session", indexes = {
        @Index(name = "idx_share_token", columnList = "token", unique = true),
        @Index(name = "idx_share_user", columnList = "user_id")
})
@Getter
@Setter
@NoArgsConstructor
public class LocationShareSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, unique = true, length = 64)
    private String token;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SharePurpose purpose;

    private boolean active;

    @Column(nullable = false)
    private Instant startedAt = Instant.now();

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant endedAt;

    private Double lastLat;
    private Double lastLng;
    private Instant lastUpdateAt;

    public boolean isLive() {
        return active && expiresAt != null && Instant.now().isBefore(expiresAt);
    }
}
