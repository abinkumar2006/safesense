package com.safesense.model;

import com.safesense.model.Enums.AreaType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Arrays;

/**
 * A neighbourhood zone with its land-use context and an hourly crowd-activity profile.
 * hourlyActivity holds 24 comma-separated values (0-100), index = hour of day.
 */
@Entity
@Table(name = "crowd_activity_zone", indexes = @Index(name = "idx_zone_latlng", columnList = "lat,lng"))
@Getter
@Setter
@NoArgsConstructor
public class CrowdActivityZone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "lat", nullable = false)
    private double lat;

    @Column(name = "lng", nullable = false)
    private double lng;

    private double radiusM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AreaType areaType;

    private boolean nearMainRoad;

    @Column(nullable = false, length = 200)
    private String hourlyActivity;

    @Transient
    private int[] parsedActivity;

    /** Crowd activity level (0-100) at the given hour (0-23). */
    public int activityAt(int hour) {
        if (parsedActivity == null) {
            parsedActivity = parse(hourlyActivity);
        }
        int h = Math.floorMod(hour, 24);
        return h < parsedActivity.length ? parsedActivity[h] : 50;
    }

    public void setHourlyProfile(int[] values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(Math.max(0, Math.min(100, values[i])));
        }
        this.hourlyActivity = sb.toString();
        this.parsedActivity = null;
    }

    public int[] getHourlyProfile() {
        return Arrays.copyOf(parse(hourlyActivity), 24);
    }

    private static int[] parse(String csv) {
        if (csv == null || csv.isBlank()) {
            int[] flat = new int[24];
            Arrays.fill(flat, 50);
            return flat;
        }
        return Arrays.stream(csv.split(",")).map(String::trim).mapToInt(Integer::parseInt).toArray();
    }
}
