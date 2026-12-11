package com.safesense.service;

import com.safesense.config.AppProperties;
import com.safesense.dto.FacilityDtos.FacilityDto;
import com.safesense.dto.SafetyDtos.*;
import com.safesense.engine.BoundingBox;
import com.safesense.engine.FeatureExtractor;
import com.safesense.engine.GeoUtils;
import com.safesense.engine.RegionData;
import com.safesense.engine.SafetyBand;
import com.safesense.engine.SafetyEngine;
import com.safesense.engine.SafetyFeatures;
import com.safesense.engine.ScoreResult;
import com.safesense.exception.ApiException;
import com.safesense.model.CrowdActivityZone;
import com.safesense.model.IncidentRecord;
import com.safesense.model.ReportStatus;
import com.safesense.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/** Loads area data and runs the Safety Intelligence Engine for points, timelines, layers and heat maps. */
@Service
public class SafetyService {

    private final StreetlightRepository streetlights;
    private final IncidentRecordRepository incidents;
    private final InfrastructureIssueRepository issues;
    private final ReportRepository reports;
    private final EmergencyFacilityRepository facilities;
    private final CrowdActivityZoneRepository zones;
    private final CorridorRepository corridors;
    private final SafetyEngine engine;
    private final FeatureExtractor extractor;
    private final AppProperties props;

    public SafetyService(StreetlightRepository streetlights, IncidentRecordRepository incidents,
                         InfrastructureIssueRepository issues, ReportRepository reports,
                         EmergencyFacilityRepository facilities, CrowdActivityZoneRepository zones,
                         CorridorRepository corridors, SafetyEngine engine, FeatureExtractor extractor,
                         AppProperties props) {
        this.streetlights = streetlights;
        this.incidents = incidents;
        this.issues = issues;
        this.reports = reports;
        this.facilities = facilities;
        this.zones = zones;
        this.corridors = corridors;
        this.engine = engine;
        this.extractor = extractor;
        this.props = props;
    }

    public ZoneId zone() {
        return props.zoneId();
    }

    public int currentHour() {
        return ZonedDateTime.now(zone()).getHour();
    }

    /** Hour of day (local) for an instant; current hour when null. */
    public int hourOf(Instant instant) {
        return instant == null ? currentHour() : instant.atZone(zone()).getHour();
    }

    /**
     * Loads everything the engine needs for a box. Signal radii are at most 400 m, so a 500 m margin is enough;
     * facilities and zones use larger margins because "nearest" can be further away.
     */
    @Transactional(readOnly = true)
    public RegionData loadRegion(BoundingBox box) {
        BoundingBox near = box.expand(500);
        BoundingBox far = box.expand(8000);
        BoundingBox zoneBox = box.expand(2000);
        return new RegionData(
                streetlights.findInBox(near.minLat(), near.minLng(), near.maxLat(), near.maxLng()),
                incidents.findInBox(near.minLat(), near.minLng(), near.maxLat(), near.maxLng()),
                issues.findInBox(near.minLat(), near.minLng(), near.maxLat(), near.maxLng()),
                reports.findInBox(near.minLat(), near.minLng(), near.maxLat(), near.maxLng()),
                facilities.findInBox(far.minLat(), far.minLng(), far.maxLat(), far.maxLng()),
                zones.findInBox(zoneBox.minLat(), zoneBox.minLng(), zoneBox.maxLat(), zoneBox.maxLng()));
    }

    public ScoreResult scoreWith(RegionData region, double lat, double lng, int hour) {
        SafetyFeatures features = extractor.extract(region, lat, lng, hour, Instant.now(), zone());
        return engine.score(features);
    }

    @Transactional(readOnly = true)
    public ScoreResult scoreAt(double lat, double lng, int hour) {
        RegionData region = loadRegion(BoundingBox.around(lat, lng, 50));
        return scoreWith(region, lat, lng, hour);
    }

    @Transactional(readOnly = true)
    public ScoreResponse score(double lat, double lng, Integer hour, Instant time) {
        validate(lat, lng);
        int h = hour != null ? checkHour(hour) : hourOf(time);
        RegionData region = loadRegion(BoundingBox.around(lat, lng, 50));
        ScoreResult result = scoreWith(region, lat, lng, h);
        CrowdActivityZone z = FeatureExtractor.nearestZone(region.zones(), lat, lng);
        String area = z != null && GeoUtils.haversine(lat, lng, z.getLat(), z.getLng()) < 3000 ? z.getName() : null;
        return ScoreResponse.of(lat, lng, area, result);
    }

    /** Score for each hour of the day at one point (drives the time slider / hourly chart). */
    @Transactional(readOnly = true)
    public TimelineResponse timeline(double lat, double lng) {
        validate(lat, lng);
        RegionData region = loadRegion(BoundingBox.around(lat, lng, 50));
        List<HourlyScore> hours = new ArrayList<>(24);
        for (int h = 0; h < 24; h++) {
            ScoreResult r = scoreWith(region, lat, lng, h);
            hours.add(new HourlyScore(h, r.score(), r.band()));
        }
        return new TimelineResponse(lat, lng, currentHour(), hours);
    }

    /** All map layers inside a bounding box. */
    @Transactional(readOnly = true)
    public AreaLayers area(double minLat, double minLng, double maxLat, double maxLng, Integer hour) {
        BoundingBox box = checkBox(minLat, minLng, maxLat, maxLng);
        int h = hour != null ? checkHour(hour) : currentHour();
        List<LightDto> lights = streetlights.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .map(s -> new LightDto(s.getId(), s.getLat(), s.getLng(), s.getStatus().name(), s.getCorridorId()))
                .toList();
        List<IncidentDto> inc = incidents.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .map(i -> new IncidentDto(i.getId(), i.getLat(), i.getLng(), i.getType(), i.getSeverity(), i.getOccurredAt()))
                .toList();
        List<IssueDto> iss = issues.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .map(i -> new IssueDto(i.getId(), i.getLat(), i.getLng(), i.getType(), i.getSeverity(), i.getStatus().name(),
                        i.getDescription()))
                .toList();
        List<FacilityDto> fac = facilities.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .map(f -> FacilityDto.of(f, null))
                .toList();
        BoundingBox zoneBox = box.expand(1000);
        List<ZoneDto> zs = zones.findInBox(zoneBox.minLat(), zoneBox.minLng(), zoneBox.maxLat(), zoneBox.maxLng()).stream()
                .map(z -> {
                    int a = z.activityAt(h);
                    boolean isolated = SafetyEngine.nightFactor(h) >= 0.5 && a < 30;
                    return new ZoneDto(z.getId(), z.getName(), z.getLat(), z.getLng(), z.getRadiusM(),
                            z.getAreaType().name(), z.isNearMainRoad(), a, isolated);
                })
                .toList();
        List<ReportPinDto> reps = reports.findInBox(box.minLat(), box.minLng(), box.maxLat(), box.maxLng()).stream()
                .filter(r -> r.getStatus() != ReportStatus.RESOLVED)
                .map(r -> new ReportPinDto(r.getId(), r.getLat(), r.getLng(), r.getCategory().name(),
                        r.getCategory().getLabel(), r.getStatus().name(), r.getUpvoteCount(), r.getDescription()))
                .toList();
        List<CorridorPinDto> cors = corridors.findAll().stream()
                .filter(c -> box.expand(1000).contains(c.getCenterLat(), c.getCenterLng()))
                .map(c -> new CorridorPinDto(c.getId(), c.getName(), c.getStatus().name(), c.getStartLat(),
                        c.getStartLng(), c.getEndLat(), c.getEndLng(), c.getCurrentScore()))
                .toList();
        return new AreaLayers(h, lights, inc, iss, fac, zs, reps, cors);
    }

    /** Grid of engine scores plus incident points for the risk / hotspot layers. */
    @Transactional(readOnly = true)
    public HeatmapResponse heatmap(double minLat, double minLng, double maxLat, double maxLng, Integer hour, Integer grid) {
        BoundingBox box = checkBox(minLat, minLng, maxLat, maxLng);
        int h = hour != null ? checkHour(hour) : currentHour();
        int n = grid == null ? 16 : Math.max(4, Math.min(30, grid));
        RegionData region = loadRegion(box);
        List<HeatCell> cells = scoreGrid(region, box, h, n);
        double cellSize = GeoUtils.haversine(box.minLat(), box.minLng(), box.minLat(), box.maxLng()) / n;
        Instant now = Instant.now();
        List<double[]> points = new ArrayList<>();
        for (IncidentRecord i : region.incidents()) {
            if (!box.contains(i.getLat(), i.getLng())) continue;
            double ageDays = Duration.between(i.getOccurredAt(), now).toDays();
            double weight = (i.getSeverity() / 5.0) * Math.exp(-Math.log(2) * Math.max(0, ageDays) / 180.0);
            points.add(new double[]{i.getLat(), i.getLng(), Math.round(weight * 100) / 100.0});
        }
        return new HeatmapResponse(h, Math.round(cellSize), cells, points);
    }

    /** n x n grid of scores at cell centres. */
    public List<HeatCell> scoreGrid(RegionData region, BoundingBox box, int hour, int n) {
        List<HeatCell> cells = new ArrayList<>(n * n);
        double dLat = (box.maxLat() - box.minLat()) / n;
        double dLng = (box.maxLng() - box.minLng()) / n;
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                double lat = box.minLat() + dLat * (r + 0.5);
                double lng = box.minLng() + dLng * (c + 0.5);
                int s = scoreWith(region, lat, lng, hour).score();
                cells.add(new HeatCell(GeoUtils.round6(lat), GeoUtils.round6(lng), s));
            }
        }
        return cells;
    }

    public String bandOf(int score) {
        return SafetyBand.of(score).name();
    }

    // ------------------------------------------------------------------ validation

    static void validate(double lat, double lng) {
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180 || Double.isNaN(lat) || Double.isNaN(lng)) {
            throw ApiException.badRequest("Invalid coordinates");
        }
    }

    static int checkHour(int hour) {
        if (hour < 0 || hour > 23) throw ApiException.badRequest("hour must be between 0 and 23");
        return hour;
    }

    static BoundingBox checkBox(double minLat, double minLng, double maxLat, double maxLng) {
        validate(minLat, minLng);
        validate(maxLat, maxLng);
        if (minLat >= maxLat || minLng >= maxLng) {
            throw ApiException.badRequest("Bounding box must have minLat < maxLat and minLng < maxLng");
        }
        BoundingBox box = new BoundingBox(minLat, minLng, maxLat, maxLng);
        if (box.diagonalM() > 40_000) {
            throw ApiException.badRequest("Area too large - zoom in (max ~40 km across)");
        }
        return box;
    }
}
