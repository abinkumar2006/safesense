package com.safesense.controller;

import com.safesense.dto.CommonDtos.PageResponse;
import com.safesense.dto.ReportDtos.*;
import com.safesense.security.UserPrincipal;
import com.safesense.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/reports")
@Tag(name = "Reports", description = "Community reporting: Report -> Verify -> Track -> Resolve")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a report (category, description, location). Add a photo with POST /{id}/photos")
    public ReportDto create(@AuthenticationPrincipal UserPrincipal principal, @Valid @RequestBody CreateReportRequest request) {
        return reportService.create(principal, request);
    }

    @PostMapping(value = "/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Attach a photo (JPEG/PNG/WebP, max 5 MB) to a report")
    public ReportDto addPhoto(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id,
                              @RequestParam("file") MultipartFile file) {
        return reportService.addPhoto(principal, id, file);
    }

    @GetMapping
    @Operation(summary = "Community reports - nearby (lat/lng/radiusM) sorted by distance, or newest first",
            description = "status accepts a lifecycle status or OPEN (anything not resolved).")
    public PageResponse<ReportDto> list(@AuthenticationPrincipal UserPrincipal principal,
                                        @RequestParam(required = false) Double lat,
                                        @RequestParam(required = false) Double lng,
                                        @RequestParam(required = false) Double radiusM,
                                        @RequestParam(required = false) String category,
                                        @RequestParam(required = false) String status,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return reportService.list(principal, lat, lng, radiusM, category, status, page, size);
    }

    @GetMapping("/mine")
    @Operation(summary = "Reports submitted by the current user")
    public PageResponse<ReportDto> mine(@AuthenticationPrincipal UserPrincipal principal,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return reportService.mine(principal, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "One report with its status history")
    public ReportDto get(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return reportService.get(principal, id);
    }

    @PostMapping("/{id}/upvote")
    @Operation(summary = "Toggle a community 'me too' upvote (raises priority)")
    public UpvoteResponse upvote(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return reportService.toggleUpvote(principal, id);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('GOVERNMENT')")
    @Operation(summary = "Move a report forward: VERIFIED, ASSIGNED (needs assignedTo), IN_PROGRESS, RESOLVED (GOVERNMENT)")
    public ReportDto updateStatus(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id,
                                  @Valid @RequestBody StatusUpdateRequest request) {
        return reportService.updateStatus(principal, id, request);
    }
}
