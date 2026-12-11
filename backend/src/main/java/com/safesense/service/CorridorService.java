package com.safesense.service;

import com.safesense.dto.GovDtos.CorridorActionRequest;
import com.safesense.dto.GovDtos.CorridorDto;
import com.safesense.dto.GovDtos.DetectionResult;
import com.safesense.engine.BoundingBox;
import com.safesense.engine.FeatureExtractor;
import com.safesense.engine.GeoUtils;
import com.safesense.engine.SafetyBand;
import com.safesense.engine.ScoreResult;
import com.safesense.exception.ApiException;
import com.safesense.model.*;
import com.safesense.model.Enums.CorridorStatus;
import com.safesense.model.Enums.IssueStatus;
import com.safesense.model.Enums.LightStatus;
import com.safesense.model.Enums.NotificationType;
import com.safesense.repository.*;
import com.safesense.service.notification.NotificationDispatcher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * High-risk corridor detection and the corridor workflow (assign -> in progress -> resolve with measured impact).
 */
@Service
public class CorridorService {

    private static final double CLUSTER_EPS_M = 220;
    private static final int CLUSTER_MIN_POINTS = 3;
    private static final int HIGH_RISK_NIGHT_SCORE = 55;

    private final CorridorRepository corridors;
    private final StreetlightRepository streetlights;
    private final InfrastructureIssueRepository issues;
    private final ReportRepository reports;
    private final IncidentRecordRepository incidents;
    private final CrowdActivityZoneRepository zones;
    private final ImpactMeasurementRepository measurements;
    private final UserRepository users;
    private final ImpactService impact;
    private final NotificationDispatcher notifier;

    public CorridorService(CorridorRepository corridors, StreetlightRepository streetlights,
                           InfrastructureIssueRepository issues, ReportRepository reports,
                           IncidentRecordRepository incidents, CrowdActivityZoneRepository zones,
                           ImpactMeasurementRepository measurements, UserRepository users, ImpactService impact,
                           NotificationDispatcher notifier) {
        this.corridors = corridors;
        this.streetlights = streetlights;
        this.issues = issues;
        this.reports = reports;
        this.incidents = incidents;
        this.zones = zones;
        this.measurements = measurements;
        this.users = users;
        this.impact = impact;
        this.notifier = notifier;
    }

    @Transactional(readOnly = true)
    public List<CorridorDto> list() {
        Map<Long, ImpactMeasurement> latestImpact = latestImpactByCorridor();
        List<CorridorDto> out = new ArrayList<>();
        for (Corridor c : corridors.findAll()) {
            ScoreResult live = impact.measure(c.getCenterLat(), c.getCenterLng());
            out.add(toDto(c, live, latestImpact.get(c.getId())));
        }
        out.sort(Comparator.comparing((CorridorDto c) -> "RESOLVED".equals(c.status()))
                .thenComparingInt(CorridorDto::currentScore));
        return out;
    }

    @Transactional
    public CorridorDto assign(Long id, Long actorId, CorridorActionRequest req) {
        Corridor c = find(id);
        if (c.getStatus() == CorridorStatus.RESOLVED) throw ApiException.badRequest("This corridor is already resolved");
        String dept = req == null || req.department() == null || req.department().isBlank() ? null : req.department().trim();
        if (dept == null) throw ApiException.badRequest("Choose a department or team to assign this corridor to");
        User actor = users.findById(actorId).orElseThrow(() -> ApiException.notFound("User"));
        c.setAssignedTo(dept);
        c.setAssignedAt(Instant.now());
        if (c.getStatus() == CorridorStatus.DETECTED) c.setStatus(CorridorStatus.ASSIGNED);
        c.setNote(noteOf(req));
        advanceLinkedReports(c, ReportStatus.ASSIGNED, "Assigned with corridor \"" + c.getName() + "\" to " + dept, actor);
        return toDto(c, impact.measure(c.getCenterLat(), c.getCenterLng()), null);
    }

    @Transactional
    public CorridorDto start(Long id, Long actorId, CorridorActionRequest req) {
        Corridor c = find(id);
        if (c.getStatus() == CorridorStatus.RESOLVED) throw ApiException.badRequest("This corridor is already resolved");
        if (c.getAssignedTo() == null) throw ApiException.badRequest("Assign the corridor to a team before starting work");
        User actor = users.findById(actorId).orElseThrow(() -> ApiException.notFound("User"));
        c.setStatus(CorridorStatus.IN_PROGRESS);
        if (noteOf(req) != null) c.setNote(noteOf(req));
        advanceLinkedReports(c, ReportStatus.IN_PROGRESS, "Work started on corridor \"" + c.getName() + "\"", actor);
        return toDto(c, impact.measure(c.getCenterLat(), c.getCenterLng()), null);
    }

    /**
     * Resolves the corridor: repairs its faulty lights and road defects, closes its reports, and records the
     * before/after night-time safety score (the impact measurement).
     */
    @Transactional
    public CorridorDto resolve(Long id, Long actorId, CorridorActionRequest req) {
        Corridor c = find(id);
        if (c.getStatus() == CorridorStatus.RESOLVED) throw ApiException.badRequest("This corridor is already resolved");
        User actor = users.findById(actorId).orElseThrow(() -> ApiException.notFound("User"));
        ScoreResult before = impact.measure(c.getCenterLat(), c.getCenterLng());

        Instant now = Instant.now();
        int lightsFixed = 0;
        for (Streetlight s : streetlights.findByCorridorId(c.getId())) {
            if (s.getStatus() == LightStatus.FAULTY) {
                s.setStatus(LightStatus.WORKING);
                s.setUpdatedAt(now);
                lightsFixed++;
            }
        }
        int roadsFixed = 0;
        for (InfrastructureIssue i : issues.findByCorridorIdAndStatus(c.getId(), IssueStatus.OPEN)) {
            i.setStatus(IssueStatus.RESOLVED);
            i.setResolvedAt(now);
            roadsFixed++;
        }
        String note = noteOf(req);
        int reportsClosed = 0;
        for (Report r : reports.findByCorridorIdAndStatusNot(c.getId(), ReportStatus.RESOLVED)) {
            for (ReportStatus step : ReportStatus.values()) {
                if (step.ordinal() > r.getStatus().ordinal() && step.ordinal() < ReportStatus.RESOLVED.ordinal()) {
                    r.addHistory(step, "Completed with corridor \"" + c.getName() + "\"", actor, now.minusSeconds(1));
                }
            }
            r.setStatus(ReportStatus.RESOLVED);
            r.setResolvedAt(now);
            r.setUpdatedAt(now);
            r.setPriorityScore(0);
            r.setResolutionNote(note != null ? note : "Resolved as part of corridor \"" + c.getName() + "\"");
            if (r.getAssignedTo() == null) r.setAssignedTo(c.getAssignedTo());
            r.addHistory(ReportStatus.RESOLVED, "Resolved with corridor \"" + c.getName() + "\"", actor, now);
            reportsClosed++;
            notifier.notifyUser(r.getReporter(), NotificationType.REPORT_STATUS, "Your report is now Resolved",
                    r.getCategory().getLabel() + " fixed as part of the " + c.getName() + " intervention.",
                    "/app/reports?focus=" + r.getId());
        }
        corridors.flush();

        ScoreResult after = impact.measure(c.getCenterLat(), c.getCenterLng());
        String intervention = String.format(Locale.ROOT, "Repaired %d streetlight%s, fixed %d road defect%s, closed %d report%s",
                lightsFixed, lightsFixed == 1 ? "" : "s", roadsFixed, roadsFixed == 1 ? "" : "s",
                reportsClosed, reportsClosed == 1 ? "" : "s");
        ImpactMeasurement m = impact.record(c.getId(), null, c.getName(), c.getCenterLat(), c.getCenterLng(),
                before, after, intervention + (note != null ? ". " + note : ""));

        c.setStatus(CorridorStatus.RESOLVED);
        c.setResolvedAt(now);
        if (c.getAssignedTo() == null) c.setAssignedTo("Rapid response team");
        if (note != null) c.setNote(note);
        refreshStats(c);
        c.setCurrentScore(after.score());
        notifier.notifyGovernment(NotificationType.SYSTEM, "Corridor resolved: " + c.getName(),
                "Night-time safety score " + before.score() + " → " + after.score() + ". " + intervention + ".", "/gov/impact");
        return toDto(c, after, m);
    }

    /** Re-runs clustering over faulty streetlights to find new high-risk corridors (and refresh open ones). */
    @Transactional
    public DetectionResult detect() {
        Map<Long, Corridor> byId = new HashMap<>();
        corridors.findAll().forEach(c -> byId.put(c.getId(), c));
        List<Streetlight> candidates = streetlights.findByStatus(LightStatus.FAULTY).stream()
                .filter(s -> s.getCorridorId() == null || byId.get(s.getCorridorId()) == null
                        || byId.get(s.getCorridorId()).getStatus() == CorridorStatus.RESOLVED)
                .toList();
        int created = 0;
        int updated = 0;
        for (List<Streetlight> cluster : cluster(candidates)) {
            double lat = cluster.stream().mapToDouble(Streetlight::getLat).average().orElse(0);
            double lng = cluster.stream().mapToDouble(Streetlight::getLng).average().orElse(0);
            Corridor existing = byId.values().stream()
                    .filter(c -> c.getStatus() != CorridorStatus.RESOLVED)
                    .filter(c -> GeoUtils.haversine(lat, lng, c.getCenterLat(), c.getCenterLng()) < 300)
                    .findFirst().orElse(null);
            if (existing != null) {
                cluster.forEach(s -> s.setCorridorId(existing.getId()));
                refreshStats(existing);
                updated++;
                continue;
            }
            ScoreResult night = impact.measure(lat, lng);
            if (night.score() >= HIGH_RISK_NIGHT_SCORE) continue;

            Corridor c = new Corridor();
            double[][] ends = farthestPair(cluster);
            c.setStartLat(ends[0][0]);
            c.setStartLng(ends[0][1]);
            c.setEndLat(ends[1][0]);
            c.setEndLng(ends[1][1]);
            c.setCenterLat(lat);
            c.setCenterLng(lng);
            c.setLengthM(Math.round(GeoUtils.haversine(ends[0], ends[1])));
            String area = areaName(lat, lng);
            c.setAreaName(area);
            c.setName((area != null ? area : "Unnamed area") + " night corridor");
            c.setStatus(CorridorStatus.DETECTED);
            c.setDetectedAt(Instant.now());
            corridors.save(c);
            byId.put(c.getId(), c);
            linkAssets(c, cluster);
            refreshStats(c);
            created++;
        }
        List<CorridorDto> all = new ArrayList<>();
        Map<Long, ImpactMeasurement> latest = latestImpactByCorridor();
        for (Corridor c : byId.values()) all.add(toDto(c, impact.measure(c.getCenterLat(), c.getCenterLng()), latest.get(c.getId())));
        all.sort(Comparator.comparing((CorridorDto c) -> "RESOLVED".equals(c.status())).thenComparingInt(CorridorDto::currentScore));
        return new DetectionResult(created, updated, all);
    }

    // ------------------------------------------------------------------ stats + recommendation

    /** Recomputes the corridor's counts, night activity, score, summary and AI recommendation. */
    public void refreshStats(Corridor c) {
        double radius = c.influenceRadiusM();
        BoundingBox box = BoundingBox.around(c.getCenterLat(), c.getCenterLng(), radius);
        List<Streetlight> lights = streetlights.findByCorridorId(c.getId());
        c.setTotalLights(lights.size());
        c.setFaultyLights((int) lights.stream().filter(s -> s.getStatus() == LightStatus.FAULTY).count());
        c.setReportCount((int) reports.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .filter(r -> r.getStatus().isOpen())
                .filter(r -> GeoUtils.haversine(c.getCenterLat(), c.getCenterLng(), r.getLat(), r.getLng()) <= radius)
                .count());
        Instant yearAgo = Instant.now().minus(Duration.ofDays(365));
        c.setIncidentCount((int) incidents.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .filter(i -> i.getOccurredAt().isAfter(yearAgo))
                .filter(i -> GeoUtils.haversine(c.getCenterLat(), c.getCenterLng(), i.getLat(), i.getLng()) <= radius)
                .count());
        c.setOpenInfraIssues((int) issues.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .filter(i -> i.getStatus() == IssueStatus.OPEN)
                .filter(i -> GeoUtils.haversine(c.getCenterLat(), c.getCenterLng(), i.getLat(), i.getLng()) <= radius)
                .count());
        BoundingBox zb = BoundingBox.around(c.getCenterLat(), c.getCenterLng(), 3000);
        CrowdActivityZone z = FeatureExtractor.nearestZone(zones.findInBox(zb.minLat(), zb.minLng(), zb.maxLat(), zb.maxLng()),
                c.getCenterLat(), c.getCenterLng());
        c.setNightActivity(z != null ? z.activityAt(ImpactService.MEASURE_HOUR) : 50);
        c.setCurrentScore(impact.measure(c.getCenterLat(), c.getCenterLng()).score());
        c.setSummary(summary(c));
        if (c.getStatus() != CorridorStatus.RESOLVED) c.setRecommendation(recommendation(c));
    }

    static String summary(Corridor c) {
        List<String> parts = new ArrayList<>();
        if (c.getFaultyLights() > 0) parts.add(c.getFaultyLights() + " faulty streetlight" + (c.getFaultyLights() == 1 ? "" : "s"));
        if (c.getNightActivity() < 30) parts.add("low nighttime activity");
        if (c.getReportCount() > 1) parts.add("multiple reports");
        else if (c.getReportCount() == 1) parts.add("1 open report");
        if (c.getIncidentCount() > 0) parts.add("historical incidents nearby");
        if (c.getOpenInfraIssues() > 0) parts.add(c.getOpenInfraIssues() + " road defect" + (c.getOpenInfraIssues() == 1 ? "" : "s"));
        if (c.getStatus() == CorridorStatus.RESOLVED) {
            return parts.isEmpty() ? "Resolved corridor: no open risk factors remain" : "Resolved corridor: " + String.join(", ", parts);
        }
        return "High-risk corridor: " + (parts.isEmpty() ? "elevated night-time risk" : String.join(", ", parts));
    }

    static String recommendation(Corridor c) {
        List<String> actions = new ArrayList<>();
        boolean lighting = c.getFaultyLights() > 0;
        boolean monitoring = c.getNightActivity() < 30 || c.getIncidentCount() >= 3;
        if (lighting && monitoring) actions.add("Repair lighting and increase monitoring in this corridor");
        else if (lighting) actions.add("Repair " + c.getFaultyLights() + " faulty streetlight" + (c.getFaultyLights() == 1 ? "" : "s") + " in this corridor");
        else if (monitoring) actions.add("Increase night-time patrols and monitoring in this corridor");
        if (c.getIncidentCount() >= 5) actions.add("add CCTV coverage at the incident hotspot");
        if (c.getOpenInfraIssues() > 0) actions.add("fix " + c.getOpenInfraIssues() + " road defect" + (c.getOpenInfraIssues() == 1 ? "" : "s"));
        if (c.getReportCount() > 0 && actions.isEmpty()) actions.add("Verify and act on the open community reports");
        if (actions.isEmpty()) return "Keep monitoring; no immediate action needed.";
        return String.join("; ", actions) + ".";
    }

    CorridorDto toDto(Corridor c, ScoreResult live, ImpactMeasurement latestImpact) {
        int score = c.getStatus() == CorridorStatus.RESOLVED && live == null ? c.getCurrentScore()
                : (live != null ? live.score() : c.getCurrentScore());
        String headline = live != null ? live.headline() : null;
        ImpactMeasurement m = latestImpact;
        if (m == null && c.getStatus() == CorridorStatus.RESOLVED) m = latestImpactByCorridor().get(c.getId());
        return new CorridorDto(c.getId(), c.getName(), c.getAreaName(), c.getStatus().name(),
                c.getStartLat(), c.getStartLng(), c.getEndLat(), c.getEndLng(), c.getCenterLat(), c.getCenterLng(),
                c.getLengthM(), c.getFaultyLights(), c.getTotalLights(), c.getReportCount(), c.getIncidentCount(),
                c.getOpenInfraIssues(), c.getNightActivity(), score, SafetyBand.of(score).name(), headline,
                c.getRecommendation(), c.getSummary(), c.getAssignedTo(), c.getNote(), c.getDetectedAt(),
                c.getAssignedAt(), c.getResolvedAt(),
                m != null ? m.getBeforeScore() : null, m != null ? m.getAfterScore() : null);
    }

    // ------------------------------------------------------------------ helpers

    private void advanceLinkedReports(Corridor c, ReportStatus target, String note, User actor) {
        Instant now = Instant.now();
        for (Report r : reports.findByCorridorIdAndStatusNot(c.getId(), ReportStatus.RESOLVED)) {
            if (!r.getStatus().canMoveTo(target)) continue;
            for (ReportStatus step : ReportStatus.values()) {
                if (step.ordinal() > r.getStatus().ordinal() && step.ordinal() < target.ordinal()) {
                    r.addHistory(step, "Completed with corridor \"" + c.getName() + "\"", actor, now.minusSeconds(1));
                }
            }
            r.setStatus(target);
            r.setUpdatedAt(now);
            if (c.getAssignedTo() != null) r.setAssignedTo(c.getAssignedTo());
            r.addHistory(target, note, actor, now);
        }
    }

    private void linkAssets(Corridor c, List<Streetlight> cluster) {
        cluster.forEach(s -> s.setCorridorId(c.getId()));
        double radius = c.influenceRadiusM();
        BoundingBox box = BoundingBox.around(c.getCenterLat(), c.getCenterLng(), radius);
        for (InfrastructureIssue i : issues.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng())) {
            if (i.getStatus() == IssueStatus.OPEN && i.getCorridorId() == null
                    && GeoUtils.haversine(c.getCenterLat(), c.getCenterLng(), i.getLat(), i.getLng()) <= radius) {
                i.setCorridorId(c.getId());
            }
        }
        for (Report r : reports.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng())) {
            if (r.getStatus().isOpen() && r.getCorridorId() == null
                    && GeoUtils.haversine(c.getCenterLat(), c.getCenterLng(), r.getLat(), r.getLng()) <= radius) {
                r.setCorridorId(c.getId());
            }
        }
    }

    /** DBSCAN-style clustering of faulty lights (eps 220 m, at least 3 lights). */
    static List<List<Streetlight>> cluster(List<Streetlight> points) {
        List<List<Streetlight>> clusters = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        for (Streetlight p : points) {
            if (!visited.add(p.getId())) continue;
            List<Streetlight> neighbours = neighbours(p, points);
            if (neighbours.size() < CLUSTER_MIN_POINTS) continue;
            List<Streetlight> cluster = new ArrayList<>();
            Deque<Streetlight> queue = new ArrayDeque<>(neighbours);
            Set<Long> inCluster = new HashSet<>();
            while (!queue.isEmpty()) {
                Streetlight q = queue.poll();
                if (inCluster.add(q.getId())) cluster.add(q);
                if (visited.add(q.getId())) {
                    List<Streetlight> qn = neighbours(q, points);
                    if (qn.size() >= CLUSTER_MIN_POINTS) queue.addAll(qn);
                }
            }
            clusters.add(cluster);
        }
        return clusters;
    }

    private static List<Streetlight> neighbours(Streetlight p, List<Streetlight> all) {
        List<Streetlight> out = new ArrayList<>();
        for (Streetlight o : all) {
            if (GeoUtils.haversine(p.getLat(), p.getLng(), o.getLat(), o.getLng()) <= CLUSTER_EPS_M) out.add(o);
        }
        return out;
    }

    private static double[][] farthestPair(List<Streetlight> cluster) {
        double best = -1;
        double[][] pair = new double[2][];
        for (Streetlight a : cluster) {
            for (Streetlight b : cluster) {
                double d = GeoUtils.haversine(a.getLat(), a.getLng(), b.getLat(), b.getLng());
                if (d > best) {
                    best = d;
                    pair[0] = new double[]{a.getLat(), a.getLng()};
                    pair[1] = new double[]{b.getLat(), b.getLng()};
                }
            }
        }
        return pair;
    }

    private String areaName(double lat, double lng) {
        BoundingBox zb = BoundingBox.around(lat, lng, 3000);
        CrowdActivityZone z = FeatureExtractor.nearestZone(zones.findInBox(zb.minLat(), zb.minLng(), zb.maxLat(), zb.maxLng()), lat, lng);
        return z == null ? null : z.getName();
    }

    private Map<Long, ImpactMeasurement> latestImpactByCorridor() {
        Map<Long, ImpactMeasurement> out = new HashMap<>();
        for (ImpactMeasurement m : measurements.findAllByOrderByMeasuredAtDesc()) {
            if (m.getCorridorId() != null) out.putIfAbsent(m.getCorridorId(), m);
        }
        return out;
    }

    private Corridor find(Long id) {
        return corridors.findById(id).orElseThrow(() -> ApiException.notFound("Corridor"));
    }

    private static String noteOf(CorridorActionRequest req) {
        return req == null || req.note() == null || req.note().isBlank() ? null : req.note().trim();
    }
}
