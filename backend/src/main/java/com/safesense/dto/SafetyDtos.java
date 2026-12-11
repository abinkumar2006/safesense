package com.safesense.dto;

import com.safesense.engine.ScoreResult;

import java.time.Instant;
import java.util.List;

public final class SafetyDtos {

    private SafetyDtos() { }

    public record ScoreResponse(double lat, double lng, String areaName, Instant computedAt, int score, String band,
                                String label, String color, String headline, List<ScoreResult.Factor> factors, int hour) {
        public static ScoreResponse of(double lat, double lng, String areaName, ScoreResult r) {
            return new ScoreResponse(lat, lng, areaName, Instant.now(), r.score(), r.band(), r.label(), r.color(),
                    r.headline(), r.factors(), r.hour());
        }
    }

    public record HourlyScore(int hour, int score, String band) { }

    public record TimelineResponse(double lat, double lng, int currentHour, List<HourlyScore> hours) { }

    public record LightDto(Long id, double lat, double lng, String status, Long corridorId) { }

    public record IncidentDto(Long id, double lat, double lng, String type, int severity, Instant occurredAt) { }

    public record IssueDto(Long id, double lat, double lng, String type, int severity, String status, String description) { }

    public record ZoneDto(Long id, String name, double lat, double lng, double radiusM, String areaType,
                          boolean nearMainRoad, int activity, boolean isolated) { }

    public record ReportPinDto(Long id, double lat, double lng, String category, String categoryLabel, String status,
                               int upvoteCount, String description) { }

    public record CorridorPinDto(Long id, String name, String status, double startLat, double startLng,
                                 double endLat, double endLng, int currentScore) { }

    public record AreaLayers(int hour,
                             List<LightDto> streetlights,
                             List<IncidentDto> incidents,
                             List<IssueDto> issues,
                             List<FacilityDtos.FacilityDto> facilities,
                             List<ZoneDto> zones,
                             List<ReportPinDto> reports,
                             List<CorridorPinDto> corridors) { }

    public record HeatCell(double lat, double lng, int score) { }

    /** incidentPoints entries are [lat, lng, weight]. */
    public record HeatmapResponse(int hour, double cellSizeM, List<HeatCell> cells, List<double[]> incidentPoints) { }
}
