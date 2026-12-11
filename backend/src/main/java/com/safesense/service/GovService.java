package com.safesense.service;

import com.safesense.config.AppProperties;
import com.safesense.dto.GovDtos.*;
import com.safesense.dto.ReportDtos.FilterOptions;
import com.safesense.dto.ReportDtos.ReportDto;
import com.safesense.dto.SafetyDtos.HeatCell;
import com.safesense.engine.BoundingBox;
import com.safesense.engine.RegionData;
import com.safesense.model.*;
import com.safesense.model.Enums.CorridorStatus;
import com.safesense.model.Enums.LightStatus;
import com.safesense.model.Enums.SosStatus;
import com.safesense.repository.*;
import com.safesense.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** Government dashboard KPIs, charts and impact tracking. */
@Service
public class GovService {

    private final ReportRepository reports;
    private final CorridorRepository corridors;
    private final SosAlertRepository sosAlerts;
    private final StreetlightRepository streetlights;
    private final CrowdActivityZoneRepository zones;
    private final ImpactMeasurementRepository measurements;
    private final SafetyScoreSnapshotRepository snapshots;
    private final SafetyService safety;
    private final ReportService reportService;
    private final AppProperties props;

    public GovService(ReportRepository reports, CorridorRepository corridors, SosAlertRepository sosAlerts,
                      StreetlightRepository streetlights, CrowdActivityZoneRepository zones,
                      ImpactMeasurementRepository measurements, SafetyScoreSnapshotRepository snapshots,
                      SafetyService safety, ReportService reportService, AppProperties props) {
        this.reports = reports;
        this.corridors = corridors;
        this.sosAlerts = sosAlerts;
        this.streetlights = streetlights;
        this.zones = zones;
        this.measurements = measurements;
        this.snapshots = snapshots;
        this.safety = safety;
        this.reportService = reportService;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard(UserPrincipal viewer) {
        ZoneId zone = props.zoneId();
        Instant now = Instant.now();
        int hour = safety.currentHour();

        // City grid around the demo centre: average score now, and high-risk cells at night
        BoundingBox city = BoundingBox.around(props.demo().centerLat(), props.demo().centerLng(), 3000);
        RegionData region = safety.loadRegion(city);
        List<HeatCell> nowGrid = safety.scoreGrid(region, city, hour, 12);
        List<HeatCell> nightGrid = safety.scoreGrid(region, city, ImpactService.MEASURE_HOUR, 12);
        int avgScore = (int) Math.round(nowGrid.stream().mapToInt(HeatCell::score).average().orElse(0));
        long highRiskZones = nightGrid.stream().filter(c -> c.score() < 40).count();

        List<Report> all = reports.findAll();
        Instant monthStart = ZonedDateTime.now(zone).withDayOfMonth(1).toLocalDate().atStartOfDay(zone).toInstant();
        long open = all.stream().filter(r -> r.getStatus().isOpen()).count();
        long resolvedThisMonth = all.stream()
                .filter(r -> r.getStatus() == ReportStatus.RESOLVED && r.getResolvedAt() != null && !r.getResolvedAt().isBefore(monthStart))
                .count();
        double avgResolutionHours = all.stream()
                .filter(r -> r.getStatus() == ReportStatus.RESOLVED && r.getResolvedAt() != null)
                .mapToDouble(r -> Duration.between(r.getCreatedAt(), r.getResolvedAt()).toMinutes() / 60.0)
                .average().orElse(0);

        Kpis kpis = new Kpis(open, highRiskZones, avgScore, resolvedThisMonth, round1(avgResolutionHours),
                corridors.countByStatusNot(CorridorStatus.RESOLVED), sosAlerts.countByStatus(SosStatus.ACTIVE),
                streetlights.countByStatus(LightStatus.FAULTY));

        // reports by category
        Map<ReportCategory, Long> byCat = all.stream().collect(Collectors.groupingBy(Report::getCategory, Collectors.counting()));
        List<CategoryCount> categories = Arrays.stream(ReportCategory.values())
                .map(c -> new CategoryCount(c.name(), c.getLabel(), byCat.getOrDefault(c, 0L)))
                .toList();

        // 30-day trend
        LocalDate today = LocalDate.now(zone);
        Map<LocalDate, long[]> trendMap = new LinkedHashMap<>();
        for (int i = 29; i >= 0; i--) trendMap.put(today.minusDays(i), new long[2]);
        for (Report r : all) {
            long[] created = trendMap.get(r.getCreatedAt().atZone(zone).toLocalDate());
            if (created != null) created[0]++;
            if (r.getResolvedAt() != null) {
                long[] resolved = trendMap.get(r.getResolvedAt().atZone(zone).toLocalDate());
                if (resolved != null) resolved[1]++;
            }
        }
        List<TrendPoint> trend = trendMap.entrySet().stream()
                .map(e -> new TrendPoint(e.getKey().toString(), e.getValue()[0], e.getValue()[1])).toList();

        // average resolution time by category
        List<ResolutionPoint> resolution = Arrays.stream(ReportCategory.values())
                .map(c -> new ResolutionPoint(c.getLabel(), round1(all.stream()
                        .filter(r -> r.getCategory() == c && r.getStatus() == ReportStatus.RESOLVED && r.getResolvedAt() != null)
                        .mapToDouble(r -> Duration.between(r.getCreatedAt(), r.getResolvedAt()).toMinutes() / 60.0)
                        .average().orElse(0))))
                .filter(p -> p.avgHours() > 0)
                .toList();

        // score by area: day (13:00) vs night (22:00) at each zone centre
        List<AreaScore> byArea = new ArrayList<>();
        BoundingBox zoneBox = city.expand(1500);
        List<CrowdActivityZone> cityZones = zones.findInBox(zoneBox.minLat(), zoneBox.minLng(), zoneBox.maxLat(), zoneBox.maxLng());
        RegionData zoneRegion = cityZones.isEmpty() ? region : safety.loadRegion(zoneBox);
        for (CrowdActivityZone z : cityZones) {
            int day = safety.scoreWith(zoneRegion, z.getLat(), z.getLng(), 13).score();
            int night = safety.scoreWith(zoneRegion, z.getLat(), z.getLng(), ImpactService.MEASURE_HOUR).score();
            byArea.add(new AreaScore(z.getName(), day, night));
        }
        byArea.sort(Comparator.comparingInt(AreaScore::night));

        // status breakdown
        Map<ReportStatus, Long> byStatus = all.stream().collect(Collectors.groupingBy(Report::getStatus, Collectors.counting()));
        List<StatusCount> statuses = Arrays.stream(ReportStatus.values())
                .map(s -> new StatusCount(s.name(), s.getLabel(), byStatus.getOrDefault(s, 0L))).toList();

        List<ReportDto> top = reportService.queue(viewer, null, "OPEN", null, null, null, 0, 5).content();

        List<ImpactMeasurement> ms = measurements.findAllByOrderByMeasuredAtDesc();
        ImpactDto latest = ms.stream().filter(m -> m.getCorridorId() != null).findFirst()
                .or(() -> ms.stream().findFirst()).map(ImpactDto::of).orElse(null);

        return new DashboardResponse(kpis, categories, trend, resolution, byArea, statuses, top, latest,
                summary(ms), hour);
    }

    @Transactional(readOnly = true)
    public ImpactResponse impact() {
        List<ImpactMeasurement> ms = measurements.findAllByOrderByMeasuredAtDesc();
        Map<Long, String> corridorNames = corridors.findAll().stream()
                .collect(Collectors.toMap(Corridor::getId, Corridor::getName));
        Map<String, Instant> interventionAt = new HashMap<>();
        for (ImpactMeasurement m : ms) {
            if (m.getCorridorId() != null) interventionAt.putIfAbsent("corridor:" + m.getCorridorId(), m.getMeasuredAt());
        }
        List<String> labels = corridorNames.keySet().stream().map(id -> "corridor:" + id).toList();
        List<SafetyScoreSnapshot> rows = labels.isEmpty() ? List.of() : snapshots.findByLabelInOrderByComputedAtAsc(labels);
        Map<String, List<SafetyScoreSnapshot>> grouped = rows.stream()
                .collect(Collectors.groupingBy(SafetyScoreSnapshot::getLabel, LinkedHashMap::new, Collectors.toList()));
        ZoneId zone = props.zoneId();
        List<ImpactSeries> series = new ArrayList<>();
        for (Map.Entry<String, List<SafetyScoreSnapshot>> e : grouped.entrySet()) {
            Long id = Long.valueOf(e.getKey().substring("corridor:".length()));
            List<SeriesPoint> points = e.getValue().stream()
                    .map(s -> new SeriesPoint(s.getComputedAt().atZone(zone).toLocalDate().toString(), s.getScore()))
                    .toList();
            series.add(new ImpactSeries(e.getKey(), corridorNames.getOrDefault(id, e.getKey()), interventionAt.get(e.getKey()), points));
        }
        return new ImpactResponse(summary(ms), ms.stream().map(ImpactDto::of).toList(), series);
    }

    @Transactional(readOnly = true)
    public FilterOptions filterOptions() {
        Set<String> areas = new TreeSet<>(reports.findDistinctAreaNames());
        zones.findAll().forEach(z -> areas.add(z.getName()));
        return new FilterOptions(new ArrayList<>(areas),
                Arrays.stream(ReportCategory.values()).map(Enum::name).toList(),
                Arrays.stream(ReportStatus.values()).map(Enum::name).toList());
    }

    static ImpactSummary summary(List<ImpactMeasurement> ms) {
        if (ms.isEmpty()) return new ImpactSummary(0, 0, 0, 0, 0);
        double before = ms.stream().mapToInt(ImpactMeasurement::getBeforeScore).average().orElse(0);
        double after = ms.stream().mapToInt(ImpactMeasurement::getAfterScore).average().orElse(0);
        int best = ms.stream().mapToInt(m -> m.getAfterScore() - m.getBeforeScore()).max().orElse(0);
        return new ImpactSummary(ms.size(), round1(before), round1(after), round1(after - before), best);
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
