package com.safesense.controller;

import com.safesense.dto.CommonDtos.PageResponse;
import com.safesense.dto.GovDtos.*;
import com.safesense.dto.ReportDtos.FilterOptions;
import com.safesense.dto.ReportDtos.ReportDto;
import com.safesense.security.UserPrincipal;
import com.safesense.service.CorridorService;
import com.safesense.service.GovService;
import com.safesense.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/gov")
@PreAuthorize("hasRole('GOVERNMENT')")
@Tag(name = "Government", description = "Dashboard, prioritised issue queue, corridors and impact (GOVERNMENT role)")
public class GovController {

    private final GovService govService;
    private final ReportService reportService;
    private final CorridorService corridorService;

    public GovController(GovService govService, ReportService reportService, CorridorService corridorService) {
        this.govService = govService;
        this.reportService = reportService;
        this.corridorService = corridorService;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "KPIs and chart data for the government dashboard")
    public DashboardResponse dashboard(@AuthenticationPrincipal UserPrincipal p) {
        return govService.dashboard(p);
    }

    @GetMapping("/issues")
    @Operation(summary = "Prioritised issue queue",
            description = "status: OPEN (default), ALL or a lifecycle status. from/to: YYYY-MM-DD (created date).")
    public PageResponse<ReportDto> issues(@AuthenticationPrincipal UserPrincipal p,
                                          @RequestParam(required = false) String category,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(required = false) String area,
                                          @RequestParam(required = false) String from,
                                          @RequestParam(required = false) String to,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return reportService.queue(p, category, status, area, from, to, page, size);
    }

    @GetMapping("/filters")
    @Operation(summary = "Values for the issue queue filters (areas, categories, statuses)")
    public FilterOptions filters() {
        return govService.filterOptions();
    }

    @GetMapping("/corridors")
    @Operation(summary = "High-risk corridors with live night-time score and AI recommendation")
    public List<CorridorDto> corridors() {
        return corridorService.list();
    }

    @PostMapping("/corridors/detect")
    @Operation(summary = "Re-run corridor detection over faulty streetlights, reports and incidents")
    public DetectionResult detect() {
        return corridorService.detect();
    }

    @PostMapping("/corridors/{id}/assign")
    @Operation(summary = "Assign a corridor to a department or team")
    public CorridorDto assign(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                              @Valid @RequestBody CorridorActionRequest request) {
        return corridorService.assign(id, p.getId(), request);
    }

    @PostMapping("/corridors/{id}/start")
    @Operation(summary = "Mark corridor work as in progress")
    public CorridorDto start(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                             @Valid @RequestBody(required = false) CorridorActionRequest request) {
        return corridorService.start(id, p.getId(), request);
    }

    @PostMapping("/corridors/{id}/resolve")
    @Operation(summary = "Resolve a corridor: repairs assets, closes reports and records before/after impact")
    public CorridorDto resolve(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                               @Valid @RequestBody(required = false) CorridorActionRequest request) {
        return corridorService.resolve(id, p.getId(), request);
    }

    @GetMapping("/impact")
    @Operation(summary = "Impact measurements (before/after scores) and corridor score history")
    public ImpactResponse impact() {
        return govService.impact();
    }
}
