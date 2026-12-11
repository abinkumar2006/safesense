package com.safesense.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;
import java.util.List;

/** Typed view of the "app" section of application.yml. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        Cors cors,
        String uploadDir,
        String frontendUrl,
        String timezone,
        Osrm osrm,
        Demo demo,
        Route route,
        Sleep sleep
) {
    public record Jwt(String secret, long expirationMinutes) { }

    public record Cors(List<String> allowedOrigins) { }

    public record Osrm(String url, boolean enabled, int timeoutMs) { }

    public record Demo(double centerLat, double centerLng, boolean seed) { }

    public record Route(double safetyWeight, double sampleSpacingM, double maxDistanceKm) { }

    public record Sleep(long watchdogMs) { }

    public ZoneId zoneId() {
        try {
            return ZoneId.of(timezone == null || timezone.isBlank() ? "Asia/Kolkata" : timezone);
        } catch (Exception e) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    /** Frontend base URL without a trailing slash (used to build tracking links). */
    public String frontendBase() {
        String base = frontendUrl == null || frontendUrl.isBlank() ? "http://localhost:5173" : frontendUrl.trim();
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }
}
