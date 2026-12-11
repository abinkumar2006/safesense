package com.safesense.controller;

import com.safesense.dto.SafetyDtos.*;
import com.safesense.service.SafetyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/safety")
@Tag(name = "Safety", description = "Dynamic Safety Score, map layers and heat map")
public class SafetyController {

    private final SafetyService safety;

    public SafetyController(SafetyService safety) {
        this.safety = safety;
    }

    @GetMapping("/score")
    @Operation(summary = "Dynamic Safety Score (0-100) with explanation for a point and time",
            description = "Pass either `hour` (0-23, local time) or `time` (ISO-8601 instant). Defaults to now.")
    public ScoreResponse score(@RequestParam double lat, @RequestParam double lng,
                               @RequestParam(required = false) Integer hour,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant time) {
        return safety.score(lat, lng, hour, time);
    }

    @GetMapping("/timeline")
    @Operation(summary = "Score for every hour of the day at a point (time-based risk)")
    public TimelineResponse timeline(@RequestParam double lat, @RequestParam double lng) {
        return safety.timeline(lat, lng);
    }

    @GetMapping("/area")
    @Operation(summary = "Map layer data inside a bounding box: streetlights, incidents, issues, facilities, zones, reports, corridors")
    public AreaLayers area(@RequestParam double minLat, @RequestParam double minLng,
                           @RequestParam double maxLat, @RequestParam double maxLng,
                           @RequestParam(required = false) Integer hour) {
        return safety.area(minLat, minLng, maxLat, maxLng, hour);
    }

    @GetMapping("/heatmap")
    @Operation(summary = "Grid of safety scores plus weighted incident points for a bounding box")
    public HeatmapResponse heatmap(@RequestParam double minLat, @RequestParam double minLng,
                                   @RequestParam double maxLat, @RequestParam double maxLng,
                                   @RequestParam(required = false) Integer hour,
                                   @RequestParam(required = false) Integer grid) {
        return safety.heatmap(minLat, minLng, maxLat, maxLng, hour, grid);
    }
}
