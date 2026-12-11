package com.safesense.controller;

import com.safesense.dto.RouteDtos.SafeRouteRequest;
import com.safesense.dto.RouteDtos.SafeRouteResponse;
import com.safesense.service.RouteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/routes")
@Tag(name = "Routes", description = "AI Safe Route")
public class RouteController {

    private final RouteService routeService;

    public RouteController(RouteService routeService) {
        this.routeService = routeService;
    }

    @PostMapping("/safe")
    @Operation(summary = "2-3 route alternatives scored for safety, ranked by safety + time",
            description = "Each route has distance, duration, average and minimum safety score, coloured segments, "
                    + "risky stretches and a recommended flag.")
    public SafeRouteResponse safe(@Valid @RequestBody SafeRouteRequest request) {
        return routeService.safeRoutes(request);
    }
}
