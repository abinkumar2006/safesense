package com.safesense.dto;

import com.safesense.model.ReportCategory;
import com.safesense.model.ReportStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ReportDtos {

    private ReportDtos() { }

    public record CreateReportRequest(
            @NotNull(message = "is required") ReportCategory category,
            @NotBlank(message = "is required") @Size(min = 10, max = 2000, message = "must be 10-2000 characters") String description,
            @NotNull(message = "is required") @DecimalMin(value = "-90", message = "must be a valid latitude")
            @DecimalMax(value = "90", message = "must be a valid latitude") Double lat,
            @NotNull(message = "is required") @DecimalMin(value = "-180", message = "must be a valid longitude")
            @DecimalMax(value = "180", message = "must be a valid longitude") Double lng
    ) { }

    public record StatusUpdateRequest(
            @NotNull(message = "is required") ReportStatus status,
            @Size(max = 1000, message = "must be at most 1000 characters") String note,
            @Size(max = 120, message = "must be at most 120 characters") String assignedTo
    ) { }

    public record HistoryDto(String status, String label, String note, String actorName, Instant changedAt) { }

    public record ReportDto(
            Long id,
            String category,
            String categoryLabel,
            String description,
            double lat,
            double lng,
            String areaName,
            String status,
            String statusLabel,
            int severity,
            double priorityScore,
            int nightScore,
            int upvoteCount,
            boolean upvotedByMe,
            int duplicateCount,
            boolean mine,
            String reporterName,
            String assignedTo,
            String resolutionNote,
            Long corridorId,
            List<String> photos,
            List<HistoryDto> history,
            Instant createdAt,
            Instant updatedAt,
            Instant resolvedAt,
            Double distanceM
    ) { }

    public record UpvoteResponse(Long reportId, boolean upvoted, int upvoteCount) { }

    public record FilterOptions(List<String> areas, List<String> categories, List<String> statuses) { }

    public static ReportCategory parseCategory(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return ReportCategory.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw com.safesense.exception.ApiException.badRequest("Unknown category '" + value + "'");
        }
    }

    public static ReportStatus parseStatus(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return ReportStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw com.safesense.exception.ApiException.badRequest("Unknown status '" + value + "'");
        }
    }
}
