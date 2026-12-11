package com.safesense.model;

import com.safesense.model.Enums.LightStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "streetlight", indexes = {
        @Index(name = "idx_streetlight_latlng", columnList = "lat,lng"),
        @Index(name = "idx_streetlight_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
public class Streetlight {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 30)
    private String poleCode;

    @Column(name = "lat", nullable = false)
    private double lat;

    @Column(name = "lng", nullable = false)
    private double lng;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private LightStatus status = LightStatus.WORKING;

    private Long corridorId;

    private Instant updatedAt = Instant.now();

    public Streetlight(String poleCode, double lat, double lng, LightStatus status) {
        this.poleCode = poleCode;
        this.lat = lat;
        this.lng = lng;
        this.status = status;
    }
}
