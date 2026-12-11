package com.safesense.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;

import java.util.List;

/** Shared request/response shapes. */
public final class CommonDtos {

    private CommonDtos() { }

    /** Paged list response used by every list endpoint. */
    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
        public static <T> PageResponse<T> of(Page<?> page, List<T> content) {
            return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }

    /** A point with an optional display label. */
    public record GeoPoint(
            @NotNull(message = "is required") @DecimalMin(value = "-90", message = "must be a valid latitude")
            @DecimalMax(value = "90", message = "must be a valid latitude") Double lat,
            @NotNull(message = "is required") @DecimalMin(value = "-180", message = "must be a valid longitude")
            @DecimalMax(value = "180", message = "must be a valid longitude") Double lng,
            @Size(max = 200) String label
    ) { }

    public record MessageResponse(String message) { }
}
