package com.safesense.service;

import com.safesense.dto.CommonDtos.PageResponse;
import com.safesense.config.AppProperties;
import com.safesense.dto.ReportDtos.*;
import com.safesense.engine.BoundingBox;
import com.safesense.engine.FeatureExtractor;
import com.safesense.engine.GeoUtils;
import com.safesense.engine.ScoreResult;
import com.safesense.exception.ApiException;
import com.safesense.model.*;
import com.safesense.model.Enums.CorridorStatus;
import com.safesense.model.Enums.IssueStatus;
import com.safesense.model.Enums.LightStatus;
import com.safesense.model.Enums.NotificationType;
import com.safesense.repository.*;
import com.safesense.security.UserPrincipal;
import com.safesense.service.notification.NotificationDispatcher;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

import static com.safesense.dto.ReportDtos.parseCategory;
import static com.safesense.dto.ReportDtos.parseStatus;

/** Community reporting: Report -> Verify -> Track -> Resolve, upvotes, duplicates and prioritisation. */
@Service
public class ReportService {

    private static final double DUPLICATE_RADIUS_M = 100;

    private final ReportRepository reports;
    private final ReportUpvoteRepository upvotes;
    private final UserRepository users;
    private final CrowdActivityZoneRepository zones;
    private final CorridorRepository corridors;
    private final StreetlightRepository streetlights;
    private final InfrastructureIssueRepository issues;
    private final IncidentRecordRepository incidents;
    private final ImpactService impact;
    private final FileStorageService storage;
    private final NotificationDispatcher notifier;
    private final AppProperties props;

    public ReportService(ReportRepository reports, ReportUpvoteRepository upvotes, UserRepository users,
                         CrowdActivityZoneRepository zones, CorridorRepository corridors,
                         StreetlightRepository streetlights, InfrastructureIssueRepository issues,
                         IncidentRecordRepository incidents, ImpactService impact, FileStorageService storage,
                         NotificationDispatcher notifier, AppProperties props) {
        this.reports = reports;
        this.upvotes = upvotes;
        this.users = users;
        this.zones = zones;
        this.corridors = corridors;
        this.streetlights = streetlights;
        this.issues = issues;
        this.incidents = incidents;
        this.impact = impact;
        this.storage = storage;
        this.notifier = notifier;
        this.props = props;
    }

    // ------------------------------------------------------------------ citizen actions

    @Transactional
    public ReportDto create(UserPrincipal principal, CreateReportRequest req) {
        User user = users.findById(principal.getId()).orElseThrow(() -> ApiException.notFound("User"));
        Report r = new Report();
        r.setReporter(user);
        r.setCategory(req.category());
        r.setDescription(req.description().trim());
        r.setLat(req.lat());
        r.setLng(req.lng());
        r.setAreaName(areaNameFor(req.lat(), req.lng()));
        ScoreResult night = impact.measure(req.lat(), req.lng());
        r.setNightScore(night.score());
        r.setSeverity(severity(req.category(), night.score()));
        r.setCorridorId(corridorFor(req.lat(), req.lng()));
        Instant now = Instant.now();
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        r.addHistory(ReportStatus.REPORTED, "Report submitted", user, now);
        reports.save(r);
        recomputePriority(r);

        notifier.notifyGovernment(NotificationType.NEW_REPORT,
                "New report: " + req.category().getLabel() + (r.getAreaName() != null ? " in " + r.getAreaName() : ""),
                abbreviate(r.getDescription(), 160), "/gov/issues?focus=" + r.getId());
        return toDtos(List.of(r), principal, null).get(0);
    }

    @Transactional
    public ReportDto addPhoto(UserPrincipal principal, Long reportId, MultipartFile file) {
        Report r = reports.findById(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        if (!r.getReporter().getId().equals(principal.getId()) && !principal.isGovernment()) {
            throw ApiException.forbidden("Only the reporter can add photos to this report");
        }
        if (r.getPhotos().size() >= 3) throw ApiException.badRequest("A report can have at most 3 photos");
        FileStorageService.StoredFile stored = storage.storeImage(file);
        ReportPhoto p = new ReportPhoto();
        p.setReport(r);
        p.setFileName(stored.fileName());
        p.setUrl(stored.url());
        p.setContentType(stored.contentType());
        p.setSizeBytes(stored.size());
        r.getPhotos().add(p);
        r.setUpdatedAt(Instant.now());
        reports.save(r);
        return toDtos(List.of(r), principal, null).get(0);
    }

    /** Community list: nearby reports when lat/lng are given (sorted by distance), otherwise newest first. */
    @Transactional(readOnly = true)
    public PageResponse<ReportDto> list(UserPrincipal principal, Double lat, Double lng, Double radiusM,
                                        String category, String status, int page, int size) {
        ReportCategory cat = parseCategory(category);
        boolean openOnly = "OPEN".equalsIgnoreCase(status);
        ReportStatus st = openOnly ? null : parseStatus(status);
        int p = Math.max(0, page);
        int s = clampSize(size);

        if (lat != null && lng != null) {
            SafetyService.validate(lat, lng);
            double radius = radiusM == null ? 1000 : Math.max(50, Math.min(5000, radiusM));
            BoundingBox box = BoundingBox.around(lat, lng, radius);
            Map<Long, Double> distances = new HashMap<>();
            List<Report> matched = new ArrayList<>();
            for (Report r : reports.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng())) {
                double d = GeoUtils.haversine(lat, lng, r.getLat(), r.getLng());
                if (d > radius) continue;
                if (cat != null && r.getCategory() != cat) continue;
                if (st != null && r.getStatus() != st) continue;
                if (openOnly && !r.getStatus().isOpen()) continue;
                distances.put(r.getId(), d);
                matched.add(r);
            }
            matched.sort(Comparator.comparingDouble(r -> distances.get(r.getId())));
            int from = Math.min(matched.size(), p * s);
            int to = Math.min(matched.size(), from + s);
            List<ReportDto> content = toDtos(matched.subList(from, to), principal, distances);
            int totalPages = (int) Math.ceil(matched.size() / (double) s);
            return new PageResponse<>(content, p, s, matched.size(), totalPages);
        }

        Specification<Report> spec = filters(cat, st, openOnly, null, null, null);
        Page<Report> result = reports.findAll(spec, PageRequest.of(p, s, Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.of(result, toDtos(result.getContent(), principal, null));
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportDto> mine(UserPrincipal principal, int page, int size) {
        Page<Report> result = reports.findByReporterIdOrderByCreatedAtDesc(principal.getId(),
                PageRequest.of(Math.max(0, page), clampSize(size)));
        return PageResponse.of(result, toDtos(result.getContent(), principal, null));
    }

    @Transactional(readOnly = true)
    public ReportDto get(UserPrincipal principal, Long id) {
        Report r = reports.findById(id).orElseThrow(() -> ApiException.notFound("Report"));
        return toDtos(List.of(r), principal, null).get(0);
    }

    /** "Me too": toggles the caller's upvote and re-ranks the report. */
    @Transactional
    public UpvoteResponse toggleUpvote(UserPrincipal principal, Long id) {
        Report r = reports.findById(id).orElseThrow(() -> ApiException.notFound("Report"));
        if (r.getReporter().getId().equals(principal.getId())) {
            throw ApiException.badRequest("You can't upvote your own report");
        }
        if (!r.getStatus().isOpen()) throw ApiException.badRequest("This report is already resolved");
        Optional<ReportUpvote> existing = upvotes.findByReportIdAndUserId(id, principal.getId());
        boolean upvoted;
        if (existing.isPresent()) {
            upvotes.delete(existing.get());
            r.setUpvoteCount(Math.max(0, r.getUpvoteCount() - 1));
            upvoted = false;
        } else {
            User user = users.findById(principal.getId()).orElseThrow(() -> ApiException.notFound("User"));
            upvotes.save(new ReportUpvote(r, user));
            r.setUpvoteCount(r.getUpvoteCount() + 1);
            upvoted = true;
        }
        recomputePriority(r);
        return new UpvoteResponse(r.getId(), upvoted, r.getUpvoteCount());
    }

    // ------------------------------------------------------------------ government workflow

    /** Prioritised issue queue for authorities (highest priority first). */
    @Transactional(readOnly = true)
    public PageResponse<ReportDto> queue(UserPrincipal principal, String category, String status, String area,
                                         String from, String to, int page, int size) {
        ReportCategory cat = parseCategory(category);
        boolean openOnly = status == null || status.isBlank() || "OPEN".equalsIgnoreCase(status);
        boolean all = "ALL".equalsIgnoreCase(status);
        ReportStatus st = (openOnly || all) ? null : parseStatus(status);
        Instant fromI = parseDate(from, false);
        Instant toI = parseDate(to, true);
        Specification<Report> spec = filters(cat, st, openOnly && !all, area, fromI, toI);
        Sort sort = Sort.by(Sort.Direction.DESC, "priorityScore").and(Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Report> result = reports.findAll(spec, PageRequest.of(Math.max(0, page), clampSize(size), sort));
        return PageResponse.of(result, toDtos(result.getContent(), principal, null));
    }

    @Transactional
    public ReportDto updateStatus(UserPrincipal principal, Long id, StatusUpdateRequest req) {
        Report r = reports.findById(id).orElseThrow(() -> ApiException.notFound("Report"));
        User actor = users.findById(principal.getId()).orElseThrow(() -> ApiException.notFound("User"));
        ReportStatus current = r.getStatus();
        ReportStatus next = req.status();
        if (!current.canMoveTo(next)) {
            throw ApiException.badRequest("Cannot move a report from " + current.getLabel() + " to " + next.getLabel());
        }
        String dept = blankToNull(req.assignedTo());
        if (next.ordinal() >= ReportStatus.ASSIGNED.ordinal() && dept == null && r.getAssignedTo() == null) {
            throw ApiException.badRequest("Choose a department or team to assign this report to");
        }
        if (dept != null) r.setAssignedTo(dept);

        Instant now = Instant.now();
        // keep the stepper consistent when steps are skipped
        for (ReportStatus step : ReportStatus.values()) {
            if (step.ordinal() > current.ordinal() && step.ordinal() < next.ordinal()) {
                r.addHistory(step, "Completed while moving to " + next.getLabel(), actor, now.minusSeconds(1));
            }
        }
        String note = blankToNull(req.note());
        String historyNote = note;
        if (next == ReportStatus.ASSIGNED && note == null) historyNote = "Assigned to " + r.getAssignedTo();
        if (next == ReportStatus.RESOLVED) {
            // measure before/after around the repair while the report still counts as open
            String fix = applyPhysicalFix(r);
            if (fix != null) historyNote = (note != null ? note + " · " : "") + fix;
            r.setResolvedAt(now);
            r.setResolutionNote(note);
        }
        r.setStatus(next);
        r.setUpdatedAt(now);
        r.addHistory(next, historyNote, actor, now);
        recomputePriority(r);

        notifier.notifyUser(r.getReporter(), NotificationType.REPORT_STATUS,
                "Your report is now " + next.getLabel(),
                r.getCategory().getLabel() + (r.getAreaName() != null ? " in " + r.getAreaName() : "")
                        + (note != null ? " — " + abbreviate(note, 140) : ""),
                "/app/reports?focus=" + r.getId());
        return toDtos(List.of(r), principal, null).get(0);
    }

    /**
     * When a lighting or road report is resolved, the matching asset is repaired and the safety score is
     * re-measured before/after, so the improvement is recorded.
     */
    private String applyPhysicalFix(Report r) {
        BoundingBox box = BoundingBox.around(r.getLat(), r.getLng(), 90);
        if (r.getCategory() == ReportCategory.FAULTY_STREETLIGHT) {
            Streetlight nearest = streetlights.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                    .filter(s -> s.getStatus() == LightStatus.FAULTY)
                    .filter(s -> GeoUtils.haversine(r.getLat(), r.getLng(), s.getLat(), s.getLng()) <= 80)
                    .min(Comparator.comparingDouble(s -> GeoUtils.haversine(r.getLat(), r.getLng(), s.getLat(), s.getLng())))
                    .orElse(null);
            if (nearest == null) return null;
            ScoreResult before = impact.measure(r.getLat(), r.getLng());
            nearest.setStatus(LightStatus.WORKING);
            nearest.setUpdatedAt(Instant.now());
            streetlights.saveAndFlush(nearest);
            ScoreResult after = afterResolution(r);
            impact.record(null, r.getId(), "Streetlight repaired" + (r.getAreaName() != null ? " — " + r.getAreaName() : ""),
                    r.getLat(), r.getLng(), before, after, "Repaired streetlight " + nullSafe(nearest.getPoleCode()));
            return "Streetlight " + nullSafe(nearest.getPoleCode()) + " marked working; night score "
                    + before.score() + " → " + after.score();
        }
        if (r.getCategory() == ReportCategory.DAMAGED_ROAD) {
            InfrastructureIssue nearest = issues.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                    .filter(i -> i.getStatus() == IssueStatus.OPEN)
                    .filter(i -> GeoUtils.haversine(r.getLat(), r.getLng(), i.getLat(), i.getLng()) <= 80)
                    .min(Comparator.comparingDouble(i -> GeoUtils.haversine(r.getLat(), r.getLng(), i.getLat(), i.getLng())))
                    .orElse(null);
            if (nearest == null) return null;
            ScoreResult before = impact.measure(r.getLat(), r.getLng());
            nearest.setStatus(IssueStatus.RESOLVED);
            nearest.setResolvedAt(Instant.now());
            issues.saveAndFlush(nearest);
            ScoreResult after = afterResolution(r);
            impact.record(null, r.getId(), "Road repaired" + (r.getAreaName() != null ? " — " + r.getAreaName() : ""),
                    r.getLat(), r.getLng(), before, after, "Fixed " + nearest.getType().toLowerCase(Locale.ROOT).replace('_', ' '));
            return "Road defect fixed; night score " + before.score() + " → " + after.score();
        }
        return null;
    }

    /** Score after the report itself is resolved (it no longer counts as an open report). */
    private ScoreResult afterResolution(Report r) {
        r.setStatus(ReportStatus.RESOLVED);
        reports.saveAndFlush(r);
        return impact.measure(r.getLat(), r.getLng());
    }

    // ------------------------------------------------------------------ priority

    /** Recomputes the queue ranking: severity, duplicates, upvotes, incident history and night-time risk. */
    public void recomputePriority(Report r) {
        if (!r.getStatus().isOpen()) {
            r.setPriorityScore(0);
            return;
        }
        BoundingBox box = BoundingBox.around(r.getLat(), r.getLng(), 320);
        long dups = reports.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .filter(o -> !Objects.equals(o.getId(), r.getId()) && o.getStatus().isOpen() && o.getCategory() == r.getCategory())
                .filter(o -> GeoUtils.haversine(r.getLat(), r.getLng(), o.getLat(), o.getLng()) <= DUPLICATE_RADIUS_M)
                .count();
        Instant yearAgo = Instant.now().minus(Duration.ofDays(365));
        long inc = incidents.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .filter(i -> i.getOccurredAt().isAfter(yearAgo))
                .filter(i -> GeoUtils.haversine(r.getLat(), r.getLng(), i.getLat(), i.getLng()) <= 300)
                .count();
        r.setPriorityScore(Math.round(priority(r.getSeverity(), dups, r.getUpvoteCount(), inc, r.getNightScore()) * 10) / 10.0);
    }

    public static double priority(int severity, long duplicates, int upvotes, long incidentsNearby, int nightScore) {
        return severity * 12.0
                + duplicates * 6.0
                + Math.min(upvotes, 20) * 3.0
                + Math.min(incidentsNearby, 10) * 2.0
                + (100 - nightScore) * 0.35;
    }

    public static int severity(ReportCategory category, int nightScore) {
        int s = category.getSeverity();
        if (nightScore < 40) s++;
        return Math.min(5, s);
    }

    // ------------------------------------------------------------------ mapping

    List<ReportDto> toDtos(List<Report> list, UserPrincipal viewer, Map<Long, Double> distances) {
        if (list.isEmpty()) return List.of();
        Map<Long, Integer> dupCounts = duplicateCounts(list);
        Set<Long> upvoted = viewer == null ? Set.of()
                : new HashSet<>(upvotes.findUpvotedReportIds(viewer.getId(), list.stream().map(Report::getId).toList()));
        boolean gov = viewer != null && viewer.isGovernment();
        List<ReportDto> out = new ArrayList<>(list.size());
        for (Report r : list) {
            boolean mine = viewer != null && r.getReporter().getId().equals(viewer.getId());
            String reporterName = gov || mine ? r.getReporter().getFullName() : r.getReporter().getFirstName();
            out.add(new ReportDto(
                    r.getId(), r.getCategory().name(), r.getCategory().getLabel(), r.getDescription(),
                    r.getLat(), r.getLng(), r.getAreaName(), r.getStatus().name(), r.getStatus().getLabel(),
                    r.getSeverity(), r.getPriorityScore(), r.getNightScore(), r.getUpvoteCount(),
                    upvoted.contains(r.getId()), dupCounts.getOrDefault(r.getId(), 0), mine, reporterName,
                    r.getAssignedTo(), r.getResolutionNote(), r.getCorridorId(),
                    r.getPhotos().stream().map(ReportPhoto::getUrl).toList(),
                    r.getHistory().stream().map(h -> new HistoryDto(h.getStatus().name(), h.getStatus().getLabel(),
                            h.getNote(), h.getActorName(), h.getChangedAt())).toList(),
                    r.getCreatedAt(), r.getUpdatedAt(), r.getResolvedAt(),
                    distances != null && distances.get(r.getId()) != null ? (double) Math.round(distances.get(r.getId())) : null));
        }
        return out;
    }

    /** For each report: other open reports of the same category within 100 m (clustered duplicates). */
    Map<Long, Integer> duplicateCounts(List<Report> list) {
        List<double[]> pts = list.stream().map(r -> new double[]{r.getLat(), r.getLng()}).toList();
        BoundingBox box = BoundingBox.of(pts).expand(DUPLICATE_RADIUS_M + 20);
        List<Report> nearby = reports.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng());
        Map<Long, Integer> out = new HashMap<>();
        for (Report r : list) {
            int count = 0;
            for (Report o : nearby) {
                if (Objects.equals(o.getId(), r.getId()) || !o.getStatus().isOpen() || o.getCategory() != r.getCategory()) continue;
                if (GeoUtils.haversine(r.getLat(), r.getLng(), o.getLat(), o.getLng()) <= DUPLICATE_RADIUS_M) count++;
            }
            out.put(r.getId(), count);
        }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    private Specification<Report> filters(ReportCategory cat, ReportStatus st, boolean openOnly, String area,
                                          Instant from, Instant to) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (cat != null) ps.add(cb.equal(root.get("category"), cat));
            if (st != null) ps.add(cb.equal(root.get("status"), st));
            if (openOnly) ps.add(cb.notEqual(root.get("status"), ReportStatus.RESOLVED));
            if (area != null && !area.isBlank()) ps.add(cb.equal(root.get("areaName"), area.trim()));
            if (from != null) ps.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), from));
            if (to != null) ps.add(cb.lessThan(root.<Instant>get("createdAt"), to));
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    private String areaNameFor(double lat, double lng) {
        BoundingBox box = BoundingBox.around(lat, lng, 3000);
        CrowdActivityZone z = FeatureExtractor.nearestZone(
                zones.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()), lat, lng);
        return z == null ? null : z.getName();
    }

    private Long corridorFor(double lat, double lng) {
        for (Corridor c : corridors.findByStatusNot(CorridorStatus.RESOLVED)) {
            if (GeoUtils.haversine(lat, lng, c.getCenterLat(), c.getCenterLng()) <= c.influenceRadiusM()) return c.getId();
        }
        return null;
    }

    private Instant parseDate(String value, boolean endExclusive) {
        if (value == null || value.isBlank()) return null;
        try {
            LocalDate d = LocalDate.parse(value.trim());
            if (endExclusive) d = d.plusDays(1);
            return d.atStartOfDay(impactZone()).toInstant();
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("Dates must use the format YYYY-MM-DD");
        }
    }

    private java.time.ZoneId impactZone() {
        return props.zoneId();
    }

    private static int clampSize(int size) {
        return Math.max(1, Math.min(100, size));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String nullSafe(String s) {
        return s == null ? "" : s;
    }

    static String abbreviate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
