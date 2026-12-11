package com.safesense.controller;

import com.safesense.config.AppProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
@Tag(name = "Health")
public class HealthController {

    private final AppProperties props;

    public HealthController(AppProperties props) {
        this.props = props;
    }

    @GetMapping("/health")
    @Operation(summary = "Liveness check plus the demo map centre")
    public Map<String, Object> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("time", Instant.now());
        body.put("timezone", props.zoneId().getId());
        body.put("demoCenter", Map.of("lat", props.demo().centerLat(), "lng", props.demo().centerLng()));
        body.put("osrmEnabled", props.osrm() != null && props.osrm().enabled());
        return body;
    }
}
