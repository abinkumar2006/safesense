package com.safesense.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.safesense.config.AppProperties;
import com.safesense.dto.RouteDtos.RiskyStretch;
import com.safesense.dto.RouteDtos.RouteOption;
import com.safesense.dto.RouteDtos.SafeRouteRequest;
import com.safesense.dto.RouteDtos.SafeRouteResponse;
import com.safesense.dto.RouteDtos.Segment;
import com.safesense.engine.BoundingBox;
import com.safesense.engine.GeoUtils;
import com.safesense.engine.RegionData;
import com.safesense.engine.SafetyBand;
import com.safesense.engine.ScoreResult;
import com.safesense.exception.ApiException;
import com.safesense.model.CrowdActivityZone;
import com.safesense.model.Enums.AreaType;
import com.safesense.repository.CrowdActivityZoneRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * AI Safe Route: fetches 2-3 alternatives (public OSRM API, or estimated polylines via seeded waypoints
 * when OSRM is unreachable), scores points every ~175 m with the engine, and ranks routes by a weighted
 * mix of contextual safety and travel time - recommending the safer path rather than the shortest.
 */
@Service
public class RouteService {

    private static final Logger log = LoggerFactory.getLogger(RouteService.class);
    private static final double DRIVING_SPEED_MPS = 7.0;  // ~25 km/h city traffic (estimates only)
    private static final double WALKING_SPEED_MPS = 1.35;

    private final SafetyService safety;
    private final CrowdActivityZoneRepository zones;
    private final AppProperties props;
    private final ObjectMapper mapper;
    private final RestClient http;

    public RouteService(SafetyService safety, CrowdActivityZoneRepository zones, AppProperties props, ObjectMapper mapper) {
        this.safety = safety;
        this.zones = zones;
        this.props = props;
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeout = props.osrm() != null && props.osrm().timeoutMs() > 0 ? props.osrm().timeoutMs() : 6000;
        factory.setConnectTimeout(Duration.ofMillis(Math.min(timeout, 4000)));
        factory.setReadTimeout(Duration.ofMillis(timeout));
        this.http = RestClient.builder()
                .requestFactory(factory)
                .defaultHeader("User-Agent", "SafeSense/1.0 (community safety demo)")
                .build();
    }

    /** A raw route before scoring. polyline holds [lat, lng] points. */
    public record Candidate(List<double[]> polyline, double distanceM, double durationS, String source) { }

    /** Not transactional on purpose: the OSRM call must not hold a database connection open. */
    public SafeRouteResponse safeRoutes(SafeRouteRequest req) {
        double[] o = {req.origin().lat(), req.origin().lng()};
        double[] d = {req.destination().lat(), req.destination().lng()};
        double direct = GeoUtils.haversine(o, d);
        double maxKm = props.route() != null && props.route().maxDistanceKm() > 0 ? props.route().maxDistanceKm() : 60;
        if (direct < 50) throw ApiException.badRequest("Origin and destination are the same place");
        if (direct > maxKm * 1000) {
            throw ApiException.badRequest(String.format(Locale.ROOT, "Routes longer than %.0f km are not supported", maxKm));
        }
        boolean walking = "walking".equalsIgnoreCase(req.mode());
        double weight = req.safetyWeight() != null ? req.safetyWeight()
                : (props.route() != null ? props.route().safetyWeight() : 0.6);
        Instant departure = req.departureTime() != null ? req.departureTime() : Instant.now();

        List<Candidate> candidates = fetchCandidates(o, d);
        String source = candidates.get(0).source();
        if (walking) {
            candidates = candidates.stream()
                    .map(c -> new Candidate(c.polyline(), c.distanceM(), c.distanceM() / WALKING_SPEED_MPS, c.source()))
                    .toList();
        }

        List<double[]> all = new ArrayList<>();
        candidates.forEach(c -> all.addAll(c.polyline()));
        RegionData region = safety.loadRegion(BoundingBox.of(all).expand(200));

        List<Scored> scored = new ArrayList<>();
        for (Candidate c : candidates) scored.add(scoreCandidate(c, region, departure));

        double minDuration = scored.stream().mapToDouble(s -> s.candidate.durationS()).min().orElse(1);
        for (Scored s : scored) {
            s.safetyValue = 0.7 * s.avg + 0.3 * s.min;
            double timeScore = 100.0 * minDuration / Math.max(1, s.candidate.durationS());
            s.combined = weight * s.safetyValue + (1 - weight) * timeScore;
        }
        Scored recommended = scored.stream().max(Comparator.comparingDouble((Scored s) -> s.combined)).orElseThrow();
        Scored fastest = scored.stream().min(Comparator.comparingDouble((Scored s) -> s.candidate.durationS())).orElseThrow();
        Scored safest = scored.stream().max(Comparator.comparingDouble((Scored s) -> s.safetyValue)).orElseThrow();

        scored.sort(Comparator.comparing((Scored s) -> s != recommended).thenComparing(s -> -s.combined));

        List<RouteOption> options = new ArrayList<>();
        int idx = 1;
        for (Scored s : scored) {
            String name;
            if (s == recommended) name = (s == safest) ? "Safest route" : "Balanced route";
            else if (s == fastest) name = "Fastest route";
            else if (s == safest) name = "Safest route";
            else name = "Alternative route";
            List<String> reasons = reasons(s, recommended, fastest, minDuration);
            options.add(new RouteOption("r" + idx++, name, s.candidate.source(),
                    Math.round(s.candidate.distanceM()), Math.round(s.candidate.durationS()),
                    (int) Math.round(s.avg), s.min, SafetyBand.of((int) Math.round(s.avg)).name(),
                    Math.round(s.combined * 10) / 10.0, s == recommended, s.highRiskCount,
                    s.candidate.polyline().stream().map(p -> new double[]{GeoUtils.round6(p[0]), GeoUtils.round6(p[1])}).toList(),
                    s.segments, s.risky, reasons));
        }
        String note = "ESTIMATED".equals(source)
                ? "Live routing (OSRM) was unreachable, so routes are estimated through known waypoints. Distances and times are approximate."
                : null;
        return new SafeRouteResponse(options, options.get(0).id(), weight, source, safety.hourOf(departure), note);
    }

    /** Main road route for a journey's deviation check (first OSRM route, else an estimated line). */
    public List<double[]> expectedRoute(double[] o, double[] d) {
        List<Candidate> list = fetchCandidates(o, d);
        return GeoUtils.downsample(list.get(0).polyline(), 400);
    }

    // ------------------------------------------------------------------ candidates

    List<Candidate> fetchCandidates(double[] o, double[] d) {
        List<Candidate> list = new ArrayList<>();
        boolean osrmEnabled = props.osrm() != null && props.osrm().enabled();
        if (osrmEnabled) {
            try {
                list.addAll(osrm(List.of(o, d), true));
            } catch (Exception e) {
                log.warn("OSRM unreachable ({}), falling back to estimated routes", e.getMessage());
            }
            double direct = GeoUtils.haversine(o, d);
            if (!list.isEmpty() && list.size() < 3) {
                for (double side : new double[]{1, -1}) {
                    if (list.size() >= 3) break;
                    double[] via = offsetMidpoint(o, d, side * clamp(0.22 * direct, 300, 2500));
                    try {
                        List<Candidate> viaRoutes = osrm(List.of(o, via, d), false);
                        if (!viaRoutes.isEmpty() && !isDuplicate(viaRoutes.get(0), list)
                                && viaRoutes.get(0).distanceM() < list.get(0).distanceM() * 1.8) {
                            list.add(viaRoutes.get(0));
                        }
                    } catch (Exception e) {
                        log.debug("OSRM via-route failed: {}", e.getMessage());
                    }
                }
            }
        }
        if (list.isEmpty()) list = fallbackCandidates(o, d);
        return list.size() > 3 ? new ArrayList<>(list.subList(0, 3)) : list;
    }

    private List<Candidate> osrm(List<double[]> points, boolean alternatives) throws Exception {
        String base = props.osrm().url();
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String coords = points.stream()
                .map(p -> String.format(Locale.ROOT, "%.6f,%.6f", p[1], p[0]))
                .collect(Collectors.joining(";"));
        String url = base + "/route/v1/driving/" + coords + "?overview=full&geometries=geojson&steps=false"
                + (alternatives ? "&alternatives=true" : "");
        String body = http.get().uri(URI.create(url)).retrieve().body(String.class);
        JsonNode root = mapper.readTree(body);
        List<Candidate> out = new ArrayList<>();
        if (!"Ok".equals(root.path("code").asText())) return out;
        for (JsonNode r : root.path("routes")) {
            List<double[]> poly = new ArrayList<>();
            for (JsonNode c : r.path("geometry").path("coordinates")) {
                poly.add(new double[]{c.get(1).asDouble(), c.get(0).asDouble()});
            }
            if (poly.size() < 2) continue;
            out.add(new Candidate(poly, r.path("distance").asDouble(), r.path("duration").asDouble(), "OSRM"));
        }
        return out;
    }

    /**
     * Fallback when OSRM is unreachable: a direct line plus detours through seeded waypoints (zone centres
     * near the trip, preferring busy main-road areas), and synthetic offsets if no waypoint fits.
     */
    List<Candidate> fallbackCandidates(double[] o, double[] d) {
        List<Candidate> out = new ArrayList<>();
        out.add(estimated(List.of(o, d)));
        double direct = GeoUtils.haversine(o, d);
        BoundingBox box = BoundingBox.of(List.of(o, d)).expand(Math.max(800, direct * 0.4));
        List<CrowdActivityZone> nearby = zones.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng());

        CrowdActivityZone[] bestPerSide = new CrowdActivityZone[2];
        double[] bestValue = {-Double.MAX_VALUE, -Double.MAX_VALUE};
        for (CrowdActivityZone z : nearby) {
            double[] p = {z.getLat(), z.getLng()};
            double detour = GeoUtils.haversine(o, p) + GeoUtils.haversine(p, d);
            if (detour > direct * 1.45 || detour < direct * 1.03) continue;
            int side = cross(o, d, p) >= 0 ? 0 : 1;
            double value = (z.isNearMainRoad() ? 2 : 0) + areaPreference(z.getAreaType()) - detour / direct;
            if (value > bestValue[side]) {
                bestValue[side] = value;
                bestPerSide[side] = z;
            }
        }
        for (int side = 0; side < 2; side++) {
            if (bestPerSide[side] != null) {
                out.add(estimated(List.of(o, new double[]{bestPerSide[side].getLat(), bestPerSide[side].getLng()}, d)));
            }
        }
        for (double s : new double[]{1, -1}) {
            if (out.size() >= 3) break;
            Candidate c = estimated(List.of(o, offsetMidpoint(o, d, s * clamp(0.2 * direct, 250, 2000)), d));
            if (!isDuplicate(c, out)) out.add(c);
        }
        return out;
    }

    private Candidate estimated(List<double[]> waypoints) {
        List<double[]> poly = new ArrayList<>();
        for (int i = 0; i < waypoints.size() - 1; i++) {
            List<double[]> leg = GeoUtils.densify(waypoints.get(i), waypoints.get(i + 1), 60);
            if (i > 0) leg = leg.subList(1, leg.size());
            poly.addAll(leg);
        }
        double length = GeoUtils.length(poly);
        return new Candidate(poly, length, length / DRIVING_SPEED_MPS, "ESTIMATED");
    }

    // ------------------------------------------------------------------ scoring

    private Scored scoreCandidate(Candidate c, RegionData region, Instant departure) {
        double spacing = props.route() != null && props.route().sampleSpacingM() > 0 ? props.route().sampleSpacingM() : 175;
        List<double[]> poly = c.polyline();
        double[] cum = GeoUtils.cumulative(poly);
        double total = cum[cum.length - 1];
        int nSeg = Math.max(1, (int) Math.ceil(total / spacing));
        double segLen = total / nSeg;

        Scored s = new Scored(c);
        List<String> headlines = new ArrayList<>();
        double sum = 0;
        int min = 100;
        for (int k = 0; k < nSeg; k++) {
            double d0 = k * segLen;
            double d1 = (k + 1) * segLen;
            double[] mid = GeoUtils.pointAt(poly, cum, (d0 + d1) / 2);
            double elapsed = c.durationS() * ((d0 + d1) / 2) / Math.max(1, total);
            int hour = safety.hourOf(departure.plusSeconds((long) elapsed));
            ScoreResult r = safety.scoreWith(region, mid[0], mid[1], hour);
            List<double[]> coords = GeoUtils.slice(poly, cum, d0, d1).stream()
                    .map(p -> new double[]{GeoUtils.round6(p[0]), GeoUtils.round6(p[1])}).toList();
            s.segments.add(new Segment(coords, r.score(), r.band()));
            s.mids.add(mid);
            headlines.add(r.headline());
            sum += r.score();
            min = Math.min(min, r.score());
        }
        s.avg = sum / nSeg;
        s.min = min;

        // merge consecutive risky segments (< 50) into stretches
        int k = 0;
        while (k < nSeg) {
            if (s.segments.get(k).score() >= 50) { k++; continue; }
            int start = k;
            int worst = k;
            while (k < nSeg && s.segments.get(k).score() < 50) {
                if (s.segments.get(k).score() < s.segments.get(worst).score()) worst = k;
                k++;
            }
            int worstScore = s.segments.get(worst).score();
            double[] at = s.mids.get((start + k - 1) / 2);
            String severity = worstScore < 40 ? "HIGH" : "CAUTION";
            if ("HIGH".equals(severity)) s.highRiskCount++;
            s.risky.add(new RiskyStretch(GeoUtils.round6(at[0]), GeoUtils.round6(at[1]),
                    Math.round((k - start) * segLen), worstScore, severity, headlines.get(worst)));
        }
        return s;
    }

    private List<String> reasons(Scored s, Scored recommended, Scored fastest, double minDuration) {
        List<String> out = new ArrayList<>();
        long extraMin = Math.round((s.candidate.durationS() - minDuration) / 60.0);
        if (s == recommended) {
            if (s == fastest) {
                out.add("Fastest option and the best balance of safety and time");
            } else {
                long gain = Math.round(s.safetyValue - fastest.safetyValue);
                out.add(String.format(Locale.ROOT, "+%d safety points for +%d min vs the fastest route", Math.max(0, gain), Math.max(0, extraMin)));
            }
        } else if (s == fastest) {
            long loss = Math.round(recommended.safetyValue - s.safetyValue);
            out.add(String.format(Locale.ROOT, "Fastest, but %d safety points lower than the recommended route", Math.max(0, loss)));
        } else {
            out.add(String.format(Locale.ROOT, "+%d min vs the fastest route", Math.max(0, extraMin)));
        }
        if (s.risky.isEmpty()) {
            out.add("No high-risk or caution stretches along the way");
        } else {
            long high = s.highRiskCount;
            long caution = s.risky.size() - high;
            double riskyLen = s.risky.stream().mapToDouble(RiskyStretch::lengthM).sum();
            out.add(String.format(Locale.ROOT, "%d high-risk and %d caution stretch%s (%s total)", high, caution,
                    caution == 1 ? "" : "es", riskyLen >= 1000 ? String.format(Locale.ROOT, "%.1f km", riskyLen / 1000) : Math.round(riskyLen) + " m"));
            RiskyStretch worst = s.risky.stream().min(Comparator.comparingInt(RiskyStretch::minScore)).orElseThrow();
            out.add("Worst stretch: " + worst.reason());
        }
        out.add(String.format(Locale.ROOT, "Average safety %d, lowest point %d", Math.round(s.avg), s.min));
        return out;
    }

    // ------------------------------------------------------------------ geometry helpers

    private static double[] offsetMidpoint(double[] o, double[] d, double offsetM) {
        double midLat = (o[0] + d[0]) / 2;
        double midLng = (o[1] + d[1]) / 2;
        double cos = Math.cos(Math.toRadians(midLat));
        double dx = (d[1] - o[1]) * cos * 111_320.0;
        double dy = (d[0] - o[0]) * 111_320.0;
        double len = Math.max(1e-6, Math.hypot(dx, dy));
        double px = -dy / len;
        double py = dx / len;
        return new double[]{midLat + py * offsetM / 111_320.0, midLng + px * offsetM / (111_320.0 * Math.max(0.01, cos))};
    }

    /** Sign tells which side of the o->d line p lies on. */
    private static double cross(double[] o, double[] d, double[] p) {
        return (d[1] - o[1]) * (p[0] - o[0]) - (d[0] - o[0]) * (p[1] - o[1]);
    }

    private static double areaPreference(AreaType t) {
        if (t == null) return 0;
        return switch (t) {
            case COMMERCIAL, TRANSIT -> 1.5;
            case RESIDENTIAL -> 1.0;
            case PARK -> 0.2;
            case INDUSTRIAL -> -0.5;
            case ISOLATED -> -1.5;
        };
    }

    private static boolean isDuplicate(Candidate c, List<Candidate> existing) {
        List<double[]> sample = GeoUtils.downsample(c.polyline(), 12);
        for (Candidate e : existing) {
            double sum = 0;
            for (double[] p : sample) sum += GeoUtils.pointToPolyline(p, e.polyline());
            if (sum / sample.size() < 60) return true;
        }
        return false;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Mutable scoring accumulator for one candidate. */
    private static final class Scored {
        final Candidate candidate;
        final List<Segment> segments = new ArrayList<>();
        final List<double[]> mids = new ArrayList<>();
        final List<RiskyStretch> risky = new ArrayList<>();
        double avg;
        int min;
        int highRiskCount;
        double safetyValue;
        double combined;

        Scored(Candidate candidate) {
            this.candidate = candidate;
        }
    }
}
