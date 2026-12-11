package com.safesense.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.Instant;
import java.util.List;

public final class RouteDtos {

    private RouteDtos() { }

    public record SafeRouteRequest(
            @NotNull(message = "is required") @Valid CommonDtos.GeoPoint origin,
            @NotNull(message = "is required") @Valid CommonDtos.GeoPoint destination,
            Instant departureTime,
            @DecimalMin(value = "0.0", message = "must be between 0 and 1")
            @DecimalMax(value = "1.0", message = "must be between 0 and 1") Double safetyWeight,
            @Pattern(regexp = "^(driving|walking)?$", message = "must be 'driving' or 'walking'") String mode
    ) { }

    /** A coloured piece of a route; coords are [lat, lng] pairs. */
    public record Segment(List<double[]> coords, int score, String band) { }

    public record RiskyStretch(double lat, double lng, double lengthM, int minScore, String severity, String reason) { }

    public record RouteOption(
            String id,
            String name,
            String source,
            double distanceM,
            double durationS,
            int avgScore,
            int minScore,
            String band,
            double combinedScore,
            boolean recommended,
            int highRiskCount,
            List<double[]> polyline,
            List<Segment> segments,
            List<RiskyStretch> riskySegments,
            List<String> reasons
    ) { }

    public record SafeRouteResponse(List<RouteOption> routes, String recommendedId, double safetyWeight,
                                    String source, int departureHour, String note) { }
}
