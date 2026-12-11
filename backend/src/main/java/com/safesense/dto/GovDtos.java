package com.safesense.dto;

import com.safesense.model.ImpactMeasurement;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** Government dashboard, corridor and impact DTOs. */
public final class GovDtos {

    private GovDtos() { }

    public record Kpis(long openReports, long highRiskZones, int avgSafetyScore, long resolvedThisMonth,
                       double avgResolutionHours, long openCorridors, long activeSos, long faultyStreetlights) { }

    public record CategoryCount(String category, String label, long count) { }

    public record TrendPoint(String date, long reported, long resolved) { }

    public record ResolutionPoint(String label, double avgHours) { }

    public record AreaScore(String area, int day, int night) { }

    public record StatusCount(String status, String label, long count) { }

    public record DashboardResponse(Kpis kpis,
                                    List<CategoryCount> reportsByCategory,
                                    List<TrendPoint> trend,
                                    List<ResolutionPoint> resolutionByCategory,
                                    List<AreaScore> scoreByArea,
                                    List<StatusCount> statusBreakdown,
                                    List<ReportDtos.ReportDto> topIssues,
                                    ImpactDto latestImpact,
                                    ImpactSummary impactSummary,
                                    int currentHour) { }

    public record CorridorDto(Long id, String name, String areaName, String status,
                              double startLat, double startLng, double endLat, double endLng,
                              double centerLat, double centerLng, double lengthM,
                              int faultyLights, int totalLights, int reportCount, int incidentCount,
                              int openInfraIssues, int nightActivity, int currentScore, String band,
                              String headline, String recommendation, String summary, String assignedTo,
                              String note, Instant detectedAt, Instant assignedAt, Instant resolvedAt,
                              Integer beforeScore, Integer afterScore) { }

    public record CorridorActionRequest(
            @Size(max = 120, message = "must be at most 120 characters") String department,
            @Size(max = 600, message = "must be at most 600 characters") String note
    ) { }

    public record DetectionResult(int created, int updated, List<CorridorDto> corridors) { }

    public record ImpactDto(Long id, Long corridorId, Long reportId, String title, double lat, double lng,
                            int beforeScore, int afterScore, int improvement, int scoreHour, String intervention,
                            String beforeHeadline, String afterHeadline, Instant measuredAt) {
        public static ImpactDto of(ImpactMeasurement m) {
            return new ImpactDto(m.getId(), m.getCorridorId(), m.getReportId(), m.getTitle(), m.getLat(), m.getLng(),
                    m.getBeforeScore(), m.getAfterScore(), m.getAfterScore() - m.getBeforeScore(), m.getScoreHour(),
                    m.getIntervention(), m.getBeforeHeadline(), m.getAfterHeadline(), m.getMeasuredAt());
        }
    }

    public record ImpactSummary(int interventions, double avgBefore, double avgAfter, double avgGain, int bestGain) { }

    public record SeriesPoint(String date, int score) { }

    public record ImpactSeries(String label, String name, Instant interventionAt, List<SeriesPoint> points) { }

    public record ImpactResponse(ImpactSummary summary, List<ImpactDto> measurements, List<ImpactSeries> series) { }
}
