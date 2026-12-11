package com.safesense.model;

import com.safesense.model.Enums.FacilityType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "emergency_facility", indexes = {
        @Index(name = "idx_facility_latlng", columnList = "lat,lng"),
        @Index(name = "idx_facility_type", columnList = "type")
})
@Getter
@Setter
@NoArgsConstructor
public class EmergencyFacility {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private FacilityType type;

    @Column(name = "lat", nullable = false)
    private double lat;

    @Column(name = "lng", nullable = false)
    private double lng;

    @Column(length = 30)
    private String phone;

    @Column(length = 300)
    private String address;

    private boolean open24h = true;

    public EmergencyFacility(String name, FacilityType type, double lat, double lng, String phone, String address) {
        this.name = name;
        this.type = type;
        this.lat = lat;
        this.lng = lng;
        this.phone = phone;
        this.address = address;
    }
}
