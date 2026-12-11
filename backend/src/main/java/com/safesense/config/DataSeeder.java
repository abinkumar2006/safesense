package com.safesense.config;

import com.safesense.engine.GeoUtils;
import com.safesense.model.*;
import com.safesense.model.Enums.*;
import com.safesense.repository.*;
import com.safesense.service.CorridorService;
import com.safesense.service.ImpactService;
import com.safesense.service.ReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Idempotent demo seed around DEMO_CENTER_LAT/LNG (default: Chennai Central).
 * Users are created only if their email is missing; city data only if no streetlights exist yet.
 *
 * Seeds: 15 zones with hourly crowd profiles, 11 emergency facilities, ~155 streetlights (~20% faulty,
 * clustered in corridors), 85+ incidents, infrastructure issues, 3 high-risk corridors (one resolved with a
 * measured 38 -> 78 improvement), 28 community reports across all statuses, guardians and notifications.
 */
@Component
@Order(1)
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    /** Reference point the seed geometry was designed around (Chennai Central). */
    private static final double REF_LAT = 13.0827;
    private static final double REF_LNG = 80.2707;

    public static final String CITIZEN_EMAIL = "citizen@safesense.com";
    public static final String GUARDIAN_EMAIL = "arjun@safesense.com";
    public static final String ADMIN_EMAIL = "admin@safesense.com";

    private final UserRepository users;
    private final GuardianContactRepository guardians;
    private final CrowdActivityZoneRepository zones;
    private final EmergencyFacilityRepository facilities;
    private final StreetlightRepository streetlights;
    private final IncidentRecordRepository incidents;
    private final InfrastructureIssueRepository issues;
    private final CorridorRepository corridors;
    private final ReportRepository reports;
    private final ReportUpvoteRepository upvotes;
    private final ImpactMeasurementRepository measurements;
    private final SafetyScoreSnapshotRepository snapshots;
    private final NotificationRepository notifications;
    private final CorridorService corridorService;
    private final ReportService reportService;
    private final ImpactService impactService;
    private final PasswordEncoder encoder;
    private final AppProperties props;

    private final Random rnd = new Random(20261210L);
    private final Instant now = Instant.now();
    private boolean realNames;

    public DataSeeder(UserRepository users, GuardianContactRepository guardians, CrowdActivityZoneRepository zones,
                      EmergencyFacilityRepository facilities, StreetlightRepository streetlights,
                      IncidentRecordRepository incidents, InfrastructureIssueRepository issues,
                      CorridorRepository corridors, ReportRepository reports, ReportUpvoteRepository upvotes,
                      ImpactMeasurementRepository measurements, SafetyScoreSnapshotRepository snapshots,
                      NotificationRepository notifications, CorridorService corridorService,
                      ReportService reportService, ImpactService impactService, PasswordEncoder encoder,
                      AppProperties props) {
        this.users = users;
        this.guardians = guardians;
        this.zones = zones;
        this.facilities = facilities;
        this.streetlights = streetlights;
        this.incidents = incidents;
        this.issues = issues;
        this.corridors = corridors;
        this.reports = reports;
        this.upvotes = upvotes;
        this.measurements = measurements;
        this.snapshots = snapshots;
        this.notifications = notifications;
        this.corridorService = corridorService;
        this.reportService = reportService;
        this.impactService = impactService;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (props.demo() == null || !props.demo().seed()) {
            log.info("Demo seeding disabled (SEED_DATA=false)");
            return;
        }
        realNames = GeoUtils.haversine(props.demo().centerLat(), props.demo().centerLng(), REF_LAT, REF_LNG) < 5000;

        User priya = user("Priya Raman", CITIZEN_EMAIL, "Citizen@123", "+91 90000 00011", Role.CITIZEN);
        User arjun = user("Arjun Kumar", GUARDIAN_EMAIL, "Citizen@123", "+91 90000 00012", Role.CITIZEN);
        User admin = user("City Safety Control Room", ADMIN_EMAIL, "Admin@123", "+91 90000 00010", Role.GOVERNMENT);
        if (priya.getSafeWord() == null) priya.setSafeWord("pineapple");

        if (guardians.countByOwnerId(priya.getId()) == 0) {
            guardian(priya, "Arjun Kumar", "+91 90000 00012", GUARDIAN_EMAIL, "Friend", arjun);
            guardian(priya, "Meena Raman", "+91 90000 00021", null, "Mother", null);
            guardian(priya, "Karthik S", null, "karthik@example.com", "Colleague", null);
        }
        if (guardians.countByOwnerId(arjun.getId()) == 0) {
            guardian(arjun, "Priya Raman", "+91 90000 00011", CITIZEN_EMAIL, "Friend", priya);
        }

        if (streetlights.count() > 0) {
            log.info("Demo city data already present - skipping city seed");
            return;
        }
        log.info("Seeding SAFE SENSE demo city data around {}, {}", props.demo().centerLat(), props.demo().centerLng());

        Map<String, CrowdActivityZone> z = seedZones();
        seedFacilities();

        // ---- corridors (geometry first so assets can be linked)
        Corridor c1 = corridor("Periamet back-lane corridor", "Periamet", p(13.0828, 80.2640), p(13.0842, 80.2690), CorridorStatus.RESOLVED);
        Corridor c2 = corridor("Basin Bridge night corridor", "Basin Bridge", p(13.0985, 80.2690), p(13.1015, 80.2752), CorridorStatus.DETECTED);
        Corridor c3 = corridor("Royapuram harbour road corridor", "Royapuram Harbour Road", p(13.1060, 80.2905), p(13.1100, 80.2955), CorridorStatus.ASSIGNED);
        c3.setAssignedTo("Electrical Dept — Zone 5");
        c3.setAssignedAt(now.minus(Duration.ofDays(4)));
        c1.setAssignedTo("Electrical Dept — Zone 6");
        c1.setAssignedAt(now.minus(Duration.ofDays(30)));
        c1.setResolvedAt(now.minus(Duration.ofDays(21)));
        c1.setDetectedAt(now.minus(Duration.ofDays(58)));
        c2.setDetectedAt(now.minus(Duration.ofDays(9)));
        c3.setDetectedAt(now.minus(Duration.ofDays(16)));
        c1.setNote("LED retrofit of 8 poles and lane resurfacing completed.");
        c1.setRecommendation("Repair lighting and increase monitoring in this corridor.");

        // ---- streetlights
        lightsAlong(c1, 8, Set.of());                       // repaired: all working now
        lightsAlong(c2, 10, Set.of(0, 1, 3, 4, 5, 7, 8));   // 7 of 10 faulty
        lightsAlong(c3, 10, Set.of(1, 2, 4, 5, 7, 9));      // 6 of 10 faulty
        int scattered = seedScatteredLights(c1);
        Streetlight veperySchoolLight = light("VP-07", p(13.0878, 80.2588), LightStatus.FAULTY, null);

        // ---- incidents
        int incidentCount = 0;
        incidentCount += incidentCluster(c2.getCenterLat(), c2.getCenterLng(), 16, 230, 10, 200, true, 2, 5);
        incidentCount += incidentCluster(c3.getCenterLat(), c3.getCenterLng(), 12, 230, 15, 260, true, 2, 4);
        incidentCount += incidentCluster(c1.getCenterLat(), c1.getCenterLng(), 6, 200, 320, 520, true, 2, 4);
        double[] riverside = p(13.0778, 80.2685);
        incidentCount += incidentCluster(riverside[0], riverside[1], 8, 180, 5, 300, true, 2, 4);
        incidentCount += scatteredIncidents(46, c1);

        // ---- infrastructure issues
        issue("OPEN_DRAIN", 4, offset(c2, 0.35), IssueStatus.OPEN, c2.getId(), "Missing drain cover beside the footpath", 15, null);
        issue("POTHOLE", 3, offset(c2, 0.7), IssueStatus.OPEN, c2.getId(), "Cluster of potholes near the underpass", 20, null);
        issue("BROKEN_FOOTPATH", 3, offset(c3, 0.3), IssueStatus.OPEN, c3.getId(), "Footpath slabs broken for 40 m", 25, null);
        issue("DAMAGED_ROAD", 4, offset(c3, 0.75), IssueStatus.OPEN, c3.getId(), "Road surface caved in near the harbour gate", 12, null);
        issue("POTHOLE", 3, offset(c1, 0.4), IssueStatus.RESOLVED, c1.getId(), "Potholes along the lane", 50, 22);
        issue("BROKEN_FOOTPATH", 2, offset(c1, 0.7), IssueStatus.RESOLVED, c1.getId(), "Uneven footpath", 45, 22);
        double[] purasaPothole = p(13.0884, 80.2512);
        issue("POTHOLE", 4, purasaPothole, IssueStatus.OPEN, null, "Deep pothole near the market", 4, null);
        issue("NO_SIGNAGE", 2, p(13.0745, 80.2615), IssueStatus.OPEN, null, "Missing pedestrian crossing sign", 30, null);
        issue("OPEN_DRAIN", 3, p(13.0952, 80.2628), IssueStatus.OPEN, null, "Open drain along the lane", 18, null);
        issue("DAMAGED_ROAD", 3, p(13.0838, 80.2428), IssueStatus.OPEN, null, "Road caved in after rain", 9, null);
        issue("BROKEN_FOOTPATH", 2, p(13.0600, 80.2752), IssueStatus.OPEN, null, "Broken kerb stones", 35, null);
        issue("POTHOLE", 2, p(13.0925, 80.2870), IssueStatus.RESOLVED, null, "Pothole at the bus bay", 60, 40);
        issue("NO_SIGNAGE", 1, p(13.0812, 80.2735), IssueStatus.RESOLVED, null, "Faded zebra crossing", 70, 50);
        issue("DAMAGED_ROAD", 3, p(13.1110, 80.2940), IssueStatus.RESOLVED, null, "Service road damage", 80, 55);
        issue("OPEN_DRAIN", 2, p(13.0760, 80.2700), IssueStatus.OPEN, null, "Drain slab missing near the riverside path", 14, null);
        issue("POTHOLE", 3, p(13.0995, 80.2595), IssueStatus.OPEN, null, "Pothole near the junction", 6, null);

        // ---- community reports (C1 reports resolved before its measured improvement)
        List<Report> seeded = new ArrayList<>();
        double[] c2p = new double[]{c2.getCenterLat(), c2.getCenterLng()};
        double[] c3p = new double[]{c3.getCenterLat(), c3.getCenterLng()};
        double[] c1p = new double[]{c1.getCenterLat(), c1.getCenterLng()};
        Report r1 = report(priya, ReportCategory.FAULTY_STREETLIGHT, "Three streetlights in a row are out near the Basin Bridge underpass. Completely dark after 8 pm.",
                jitter(c2p, 30), ReportStatus.VERIFIED, 12, null, 9, null, c2.getId(), admin);
        seeded.add(r1);
        seeded.add(report(arjun, ReportCategory.FAULTY_STREETLIGHT, "Streetlights on this stretch have not worked for over a week.",
                jitter(c2p, 35), ReportStatus.REPORTED, 6, null, 3, null, c2.getId(), admin));
        seeded.add(report(priya, ReportCategory.UNSAFE_LOCATION, "Deserted stretch with no shops open at night; people loitering near the closed warehouse gate.",
                offset(c2, 0.8), ReportStatus.VERIFIED, 9, null, 6, null, c2.getId(), admin));
        seeded.add(report(priya, ReportCategory.HARASSMENT_INCIDENT, "Was followed by two men on a bike while walking home around 10 pm.",
                offset(c2, 0.25), ReportStatus.REPORTED, 3, null, 4, null, c2.getId(), admin));
        seeded.add(report(arjun, ReportCategory.DAMAGED_ROAD, "Large drain cover missing next to the footpath — dangerous in the dark.",
                offset(c2, 0.36), ReportStatus.ASSIGNED, 15, null, 5, "Storm Water Drains Dept", c2.getId(), admin));
        seeded.add(report(arjun, ReportCategory.FAULTY_STREETLIGHT, "Harbour approach road lights flicker and go off after 11 pm.",
                jitter(c3p, 30), ReportStatus.ASSIGNED, 18, null, 7, "Electrical Dept — Zone 5", c3.getId(), admin));
        seeded.add(report(priya, ReportCategory.UNSAFE_LOCATION, "No lights and nobody around near the container yard wall at night.",
                offset(c3, 0.65), ReportStatus.VERIFIED, 10, null, 5, null, c3.getId(), admin));
        seeded.add(report(arjun, ReportCategory.DAMAGED_ROAD, "Broken footpath forces pedestrians onto the road near the harbour gate.",
                offset(c3, 0.3), ReportStatus.IN_PROGRESS, 25, null, 3, "Roads Dept", c3.getId(), admin));
        seeded.add(report(priya, ReportCategory.FAULTY_STREETLIGHT, "Most streetlights in the Periamet back lane are out.",
                jitter(c1p, 25), ReportStatus.RESOLVED, 52, 21, 11, "Electrical Dept — Zone 6", c1.getId(), admin));
        seeded.add(report(arjun, ReportCategory.UNSAFE_LOCATION, "Dark lane that women avoid after 8 pm.",
                offset(c1, 0.3), ReportStatus.RESOLVED, 47, 21, 6, "Electrical Dept — Zone 6", c1.getId(), admin));
        seeded.add(report(arjun, ReportCategory.DAMAGED_ROAD, "Potholes along the lane make it hard to walk at night.",
                offset(c1, 0.4), ReportStatus.RESOLVED, 44, 22, 4, "Roads Dept", c1.getId(), admin));
        seeded.add(report(priya, ReportCategory.UNSAFE_LOCATION, "Riverside walkway is isolated in the evenings, with poor visibility.",
                jitter(riverside, 40), ReportStatus.VERIFIED, 8, null, 5, null, null, admin));
        seeded.add(report(arjun, ReportCategory.HARASSMENT_INCIDENT, "Chain-snatching attempt near the riverside bus stop.",
                jitter(riverside, 60), ReportStatus.ASSIGNED, 5, null, 8, "Police — Egmore", null, admin));
        seeded.add(report(arjun, ReportCategory.TRAFFIC_ISSUE, "Signal at the junction not working during peak hours.",
                p(13.0738, 80.2622), ReportStatus.IN_PROGRESS, 7, null, 6, "Traffic Police", null, admin));
        Report vepery = report(priya, ReportCategory.FAULTY_STREETLIGHT, "Streetlight outside the school gate is off; children walk here after tuition.",
                new double[]{veperySchoolLight.getLat() + 0.0001, veperySchoolLight.getLng()}, ReportStatus.REPORTED, 2, null, 1, null, null, admin);
        seeded.add(vepery);
        seeded.add(report(arjun, ReportCategory.DAMAGED_ROAD, "Deep pothole in the middle of the road near the market.",
                purasaPothole, ReportStatus.VERIFIED, 4, null, 3, null, null, admin));
        seeded.add(report(priya, ReportCategory.OTHER, "Stray dogs chasing two-wheelers at night.",
                p(13.0958, 80.2615), ReportStatus.REPORTED, 1, null, 2, null, null, admin));
        seeded.add(report(priya, ReportCategory.TRAFFIC_ISSUE, "Illegal parking blocks the footpath near the station.",
                p(13.0818, 80.2742), ReportStatus.RESOLVED, 9, 2, 2, "Traffic Police", null, admin));
        seeded.add(report(arjun, ReportCategory.FAULTY_STREETLIGHT, "Light near the bus stop is broken.",
                p(13.0945, 80.2858), ReportStatus.RESOLVED, 8, 4, 3, "Electrical Dept — Zone 5", null, admin));
        seeded.add(report(priya, ReportCategory.UNSAFE_LOCATION, "Pedestrian subway is dark and people avoid it at night.",
                p(13.0822, 80.2765), ReportStatus.IN_PROGRESS, 14, null, 7, "Corporation — Zone 5", null, admin));
        seeded.add(report(arjun, ReportCategory.OTHER, "Overflowing garbage bins near the bus terminus.",
                p(13.0910, 80.2895), ReportStatus.ASSIGNED, 11, null, 2, "Solid Waste Management", null, admin));
        seeded.add(report(priya, ReportCategory.HARASSMENT_INCIDENT, "Eve-teasing near the college bus stop in the evenings.",
                p(13.0592, 80.2768), ReportStatus.VERIFIED, 6, null, 9, null, null, admin));
        seeded.add(report(arjun, ReportCategory.TRAFFIC_ISSUE, "No pedestrian crossing near the hospital entrance.",
                p(13.0804, 80.2768), ReportStatus.REPORTED, 3, null, 4, null, null, admin));
        seeded.add(report(priya, ReportCategory.DAMAGED_ROAD, "Road caved in after rain and the barricade is missing.",
                p(13.0838, 80.2430), ReportStatus.IN_PROGRESS, 9, null, 5, "Roads Dept", null, admin));
        seeded.add(report(priya, ReportCategory.FAULTY_STREETLIGHT, "Two lights out on the main road.",
                p(13.0826, 80.2445), ReportStatus.RESOLVED, 7, 3, 2, "Electrical Dept — Zone 8", null, admin));
        seeded.add(report(arjun, ReportCategory.OTHER, "Open electrical junction box on the footpath.",
                p(13.0748, 80.2726), ReportStatus.VERIFIED, 5, null, 6, null, null, admin));
        seeded.add(report(priya, ReportCategory.UNSAFE_LOCATION, "Abandoned building used by drug users at night.",
                p(13.0968, 80.2640), ReportStatus.REPORTED, 2, null, 3, null, null, admin));
        seeded.add(report(arjun, ReportCategory.TRAFFIC_ISSUE, "Speeding vehicles on the service road at night.",
                p(13.1118, 80.2945), ReportStatus.RESOLVED, 40, 33, 1, "Traffic Police", null, admin));
        reports.flush();

        // night scores, severity and priority now that all data exists
        for (Report r : seeded) {
            int night = impactService.measure(r.getLat(), r.getLng()).score();
            r.setNightScore(night);
            r.setSeverity(ReportService.severity(r.getCategory(), night));
            r.setAreaName(nearestZoneName(z.values(), r.getLat(), r.getLng()));
            reportService.recomputePriority(r);
        }
        // a few real "me too" rows so upvotedByMe shows in the UI
        upvotes.save(new ReportUpvote(r1, arjun));
        upvotes.save(new ReportUpvote(seeded.get(1), priya));
        upvotes.save(new ReportUpvote(seeded.get(5), priya));

        // ---- corridor stats, impact history and snapshots
        for (Corridor c : List.of(c1, c2, c3)) corridorService.refreshStats(c);
        c1.setRecommendation("Repair lighting and increase monitoring in this corridor.");
        seedImpactHistory(c1, c2, c3);

        // ---- notifications
        seedNotification(priya, NotificationType.REPORT_STATUS, "Your report is now Verified",
                "Faulty streetlight near Basin Bridge was verified by the city team.", "/app/reports?focus=" + r1.getId(), 11);
        seedNotification(priya, NotificationType.SYSTEM, "Welcome to SAFE SENSE",
                "Check a place's safety score, plan a safe route and add your Guardian Circle.", "/app", 0);
        seedNotification(admin, NotificationType.SYSTEM, "Corridor resolved: " + c1.getName(),
                "Night-time safety score 38 → 78 after LED retrofit and lane repairs.", "/gov/impact", 21);
        seedNotification(admin, NotificationType.NEW_REPORT, "New report: Faulty streetlight in Vepery",
                abbreviate(vepery.getDescription()), "/gov/issues?focus=" + vepery.getId(), 2);

        log.info("Seed complete: {} zones, {} streetlights ({} scattered), {} incidents, {} reports, {} corridors",
                zones.count(), streetlights.count(), scattered, incidentCount, reports.count(), corridors.count());
    }

    // ------------------------------------------------------------------ zones & facilities

    private Map<String, CrowdActivityZone> seedZones() {
        Object[][] defs = {
                {"Park Town", 13.0810, 80.2750, 600, AreaType.TRANSIT, true},
                {"Egmore", 13.0732, 80.2609, 700, AreaType.COMMERCIAL, true},
                {"George Town", 13.0950, 80.2850, 650, AreaType.COMMERCIAL, true},
                {"Parrys Corner", 13.0905, 80.2890, 450, AreaType.COMMERCIAL, true},
                {"Vepery", 13.0870, 80.2600, 550, AreaType.RESIDENTIAL, false},
                {"Periamet", 13.0835, 80.2665, 450, AreaType.RESIDENTIAL, true},
                {"Choolai", 13.0960, 80.2620, 600, AreaType.RESIDENTIAL, false},
                {"Purasawalkam", 13.0880, 80.2500, 700, AreaType.COMMERCIAL, true},
                {"Chintadripet", 13.0745, 80.2730, 450, AreaType.RESIDENTIAL, false},
                {"Basin Bridge", 13.1000, 80.2720, 650, AreaType.INDUSTRIAL, false},
                {"Royapuram Harbour Road", 13.1080, 80.2930, 700, AreaType.INDUSTRIAL, false},
                {"Cooum Riverside", 13.0778, 80.2685, 300, AreaType.ISOLATED, false},
                {"Island Grounds", 13.0785, 80.2800, 420, AreaType.PARK, false},
                {"Triplicane", 13.0590, 80.2760, 700, AreaType.RESIDENTIAL, true},
                {"Kilpauk", 13.0830, 80.2430, 700, AreaType.RESIDENTIAL, true},
        };
        Map<String, CrowdActivityZone> out = new LinkedHashMap<>();
        int ward = 1;
        for (Object[] d : defs) {
            CrowdActivityZone zone = new CrowdActivityZone();
            String name = realNames ? (String) d[0] : "Ward " + ward;
            zone.setName(name);
            double[] pos = p((double) d[1], (double) d[2]);
            zone.setLat(pos[0]);
            zone.setLng(pos[1]);
            zone.setRadiusM(((Integer) d[3]).doubleValue());
            AreaType type = (AreaType) d[4];
            zone.setAreaType(type);
            zone.setNearMainRoad((Boolean) d[5]);
            int[] profile = profile(type);
            for (int i = 0; i < 24; i++) profile[i] = Math.max(0, Math.min(100, profile[i] + rnd.nextInt(7) - 3));
            zone.setHourlyProfile(profile);
            zones.save(zone);
            out.put((String) d[0], zone);
            ward++;
        }
        return out;
    }

    static int[] profile(AreaType type) {
        return switch (type) {
            case COMMERCIAL -> new int[]{15, 10, 8, 6, 6, 10, 25, 45, 65, 75, 80, 85, 85, 85, 80, 80, 85, 90, 90, 85, 70, 55, 50, 25};
            case TRANSIT -> new int[]{30, 20, 15, 12, 15, 30, 55, 80, 90, 85, 80, 80, 80, 80, 80, 85, 90, 95, 95, 90, 80, 70, 65, 45};
            case RESIDENTIAL -> new int[]{8, 5, 4, 4, 6, 20, 45, 60, 55, 45, 40, 40, 45, 40, 40, 45, 55, 65, 70, 65, 55, 45, 40, 15};
            case PARK -> new int[]{3, 2, 2, 2, 5, 35, 55, 45, 30, 25, 25, 25, 25, 25, 30, 40, 55, 60, 50, 35, 20, 12, 10, 4};
            case INDUSTRIAL -> new int[]{8, 6, 6, 6, 10, 25, 50, 70, 75, 75, 70, 70, 70, 70, 70, 70, 60, 45, 30, 20, 15, 12, 12, 8};
            case ISOLATED -> new int[]{3, 2, 2, 2, 3, 10, 20, 25, 25, 25, 25, 25, 25, 25, 25, 25, 25, 20, 15, 10, 6, 5, 4, 3};
        };
    }

    private void seedFacilities() {
        Object[][] defs = {
                {"Flower Bazaar Police Station", FacilityType.POLICE, 13.0915, 80.2835, "100"},
                {"Egmore Police Station", FacilityType.POLICE, 13.0790, 80.2600, "100"},
                {"Periamet Police Station", FacilityType.POLICE, 13.0848, 80.2680, "100"},
                {"Triplicane Police Station", FacilityType.POLICE, 13.0585, 80.2770, "100"},
                {"Royapuram Police Station", FacilityType.POLICE, 13.1150, 80.2985, "100"},
                {"Rajiv Gandhi Govt. General Hospital", FacilityType.HOSPITAL, 13.0806, 80.2777, "108"},
                {"Govt. Hospital for Women & Children, Egmore", FacilityType.HOSPITAL, 13.0745, 80.2565, "108"},
                {"Govt. Stanley Hospital", FacilityType.HOSPITAL, 13.1065, 80.2870, "108"},
                {"Kilpauk Medical College Hospital", FacilityType.HOSPITAL, 13.0815, 80.2430, "108"},
                {"Esplanade Fire Station", FacilityType.FIRE, 13.0895, 80.2860, "101"},
                {"Egmore Fire Station", FacilityType.FIRE, 13.0760, 80.2640, "101"},
                {"Vyasarpadi Fire Station", FacilityType.FIRE, 13.1180, 80.2600, "101"},
        };
        int i = 1;
        for (Object[] d : defs) {
            double[] pos = p((double) d[2], (double) d[3]);
            FacilityType type = (FacilityType) d[1];
            String name = realNames ? (String) d[0] : type.name().charAt(0) + type.name().substring(1).toLowerCase() + " facility " + i;
            EmergencyFacility f = new EmergencyFacility(name, type, pos[0], pos[1], (String) d[4],
                    realNames ? "Chennai (approximate demo location)" : "Demo location");
            facilities.save(f);
            i++;
        }
    }

    // ------------------------------------------------------------------ lights

    private Corridor corridor(String name, String areaKey, double[] start, double[] end, CorridorStatus status) {
        Corridor c = new Corridor();
        c.setName(realNames ? name : "Corridor " + (corridors.count() + 1));
        c.setAreaName(realNames ? areaKey : null);
        c.setStartLat(start[0]);
        c.setStartLng(start[1]);
        c.setEndLat(end[0]);
        c.setEndLng(end[1]);
        c.setCenterLat((start[0] + end[0]) / 2);
        c.setCenterLng((start[1] + end[1]) / 2);
        c.setLengthM(Math.round(GeoUtils.haversine(start, end)));
        c.setStatus(status);
        return corridors.save(c);
    }

    private void lightsAlong(Corridor c, int count, Set<Integer> faultyIdx) {
        String prefix = c.getName().substring(0, 2).toUpperCase(Locale.ROOT);
        for (int i = 0; i < count; i++) {
            double t = count == 1 ? 0.5 : (double) i / (count - 1);
            double lat = c.getStartLat() + (c.getEndLat() - c.getStartLat()) * t + (rnd.nextDouble() - 0.5) * 0.00012;
            double lng = c.getStartLng() + (c.getEndLng() - c.getStartLng()) * t + (rnd.nextDouble() - 0.5) * 0.00012;
            light(prefix + "-" + c.getId() + "-" + (i + 1), new double[]{lat, lng},
                    faultyIdx.contains(i) ? LightStatus.FAULTY : LightStatus.WORKING, c.getId());
        }
    }

    /** ~125 lights along main roads between zone centres; ~11% faulty (none near the repaired corridor). */
    private int seedScatteredLights(Corridor repaired) {
        double[][][] roads = {
                {p(13.0810, 80.2750), p(13.0732, 80.2609)},
                {p(13.0810, 80.2750), p(13.0950, 80.2850)},
                {p(13.0732, 80.2609), p(13.0880, 80.2500)},
                {p(13.0880, 80.2500), p(13.0830, 80.2430)},
                {p(13.0810, 80.2750), p(13.0590, 80.2760)},
                {p(13.0905, 80.2890), p(13.1080, 80.2930)},
                {p(13.0870, 80.2600), p(13.0960, 80.2620)},
                {p(13.0732, 80.2609), p(13.0745, 80.2730)},
        };
        int count = 0;
        int n = 1;
        for (double[][] road : roads) {
            List<double[]> pts = GeoUtils.densify(road[0], road[1], 110);
            for (double[] pt : pts) {
                if (count >= 125) break;
                double lat = pt[0] + (rnd.nextDouble() - 0.5) * 0.0002;
                double lng = pt[1] + (rnd.nextDouble() - 0.5) * 0.0002;
                boolean nearRepaired = GeoUtils.haversine(lat, lng, repaired.getCenterLat(), repaired.getCenterLng()) < 350;
                LightStatus status = !nearRepaired && rnd.nextDouble() < 0.11 ? LightStatus.FAULTY : LightStatus.WORKING;
                light("SL-" + (n++), new double[]{lat, lng}, status, null);
                count++;
            }
        }
        return count;
    }

    private Streetlight light(String code, double[] pos, LightStatus status, Long corridorId) {
        Streetlight s = new Streetlight(code, pos[0], pos[1], status);
        s.setCorridorId(corridorId);
        s.setUpdatedAt(now.minus(Duration.ofDays(rnd.nextInt(60))));
        return streetlights.save(s);
    }

    // ------------------------------------------------------------------ incidents & issues

    private static final String[] INCIDENT_TYPES = {"THEFT", "CHAIN_SNATCHING", "HARASSMENT", "ROBBERY", "ASSAULT", "VEHICLE_THEFT", "ACCIDENT"};

    private int incidentCluster(double lat, double lng, int count, double radiusM, int minDays, int maxDays,
                                boolean night, int minSev, int maxSev) {
        for (int i = 0; i < count; i++) {
            double r = radiusM * Math.sqrt(rnd.nextDouble());
            double a = rnd.nextDouble() * Math.PI * 2;
            double ilat = lat + GeoUtils.metersToLatDegrees(r * Math.sin(a));
            double ilng = lng + GeoUtils.metersToLngDegrees(r * Math.cos(a), lat);
            int days = minDays + rnd.nextInt(Math.max(1, maxDays - minDays));
            int hour = night ? new int[]{20, 21, 22, 23, 0, 1, 2}[rnd.nextInt(7)] : 8 + rnd.nextInt(12);
            incident(ilat, ilng, days, hour, minSev + rnd.nextInt(maxSev - minSev + 1));
        }
        return count;
    }

    private int scatteredIncidents(int count, Corridor keepClear) {
        int made = 0;
        while (made < count) {
            double r = 3200 * Math.sqrt(rnd.nextDouble());
            double a = rnd.nextDouble() * Math.PI * 2;
            double lat = props.demo().centerLat() + GeoUtils.metersToLatDegrees(r * Math.sin(a));
            double lng = props.demo().centerLng() + GeoUtils.metersToLngDegrees(r * Math.cos(a), lat);
            if (GeoUtils.haversine(lat, lng, keepClear.getCenterLat(), keepClear.getCenterLng()) < 500) continue;
            int hour = rnd.nextDouble() < 0.6 ? new int[]{18, 19, 20, 21, 22, 23, 0}[rnd.nextInt(7)] : 7 + rnd.nextInt(11);
            incident(lat, lng, rnd.nextInt(540), hour, 1 + rnd.nextInt(4));
            made++;
        }
        return made;
    }

    private void incident(double lat, double lng, int daysAgo, int localHour, int severity) {
        IncidentRecord i = new IncidentRecord();
        i.setType(INCIDENT_TYPES[rnd.nextInt(INCIDENT_TYPES.length)]);
        i.setSeverity(severity);
        i.setLat(lat);
        i.setLng(lng);
        Instant day = now.minus(Duration.ofDays(daysAgo));
        i.setOccurredAt(day.atZone(props.zoneId()).withHour(localHour).withMinute(rnd.nextInt(60)).toInstant());
        i.setDescription("Historical record (demo data)");
        incidents.save(i);
    }

    private void issue(String type, int severity, double[] pos, IssueStatus status, Long corridorId, String description,
                       int reportedDaysAgo, Integer resolvedDaysAgo) {
        InfrastructureIssue i = new InfrastructureIssue();
        i.setType(type);
        i.setSeverity(severity);
        i.setLat(pos[0]);
        i.setLng(pos[1]);
        i.setStatus(status);
        i.setCorridorId(corridorId);
        i.setDescription(description);
        i.setReportedAt(now.minus(Duration.ofDays(reportedDaysAgo)));
        if (resolvedDaysAgo != null) i.setResolvedAt(now.minus(Duration.ofDays(resolvedDaysAgo)));
        issues.save(i);
    }

    // ------------------------------------------------------------------ reports

    private Report report(User reporter, ReportCategory category, String description, double[] pos, ReportStatus status,
                          int createdDaysAgo, Integer resolvedDaysAgo, int upvoteCount, String assignedTo,
                          Long corridorId, User admin) {
        Report r = new Report();
        r.setReporter(reporter);
        r.setCategory(category);
        r.setDescription(description);
        r.setLat(pos[0]);
        r.setLng(pos[1]);
        r.setStatus(status);
        r.setUpvoteCount(upvoteCount);
        r.setAssignedTo(status.ordinal() >= ReportStatus.ASSIGNED.ordinal() ? assignedTo : null);
        r.setCorridorId(corridorId);
        Instant created = now.minus(Duration.ofDays(createdDaysAgo)).minus(Duration.ofHours(rnd.nextInt(10)));
        r.setCreatedAt(created);
        Instant end = resolvedDaysAgo != null ? now.minus(Duration.ofDays(resolvedDaysAgo)) : now.minus(Duration.ofHours(3));
        if (end.isBefore(created)) end = created.plus(Duration.ofHours(6));
        r.addHistory(ReportStatus.REPORTED, "Report submitted", reporter, created);
        int steps = status.ordinal();
        for (int s = 1; s <= steps; s++) {
            ReportStatus st = ReportStatus.values()[s];
            Instant at = created.plusMillis((long) ((end.toEpochMilli() - created.toEpochMilli()) * (s / (double) steps)));
            String note = switch (st) {
                case VERIFIED -> "Verified by field inspection";
                case ASSIGNED -> "Assigned to " + (assignedTo != null ? assignedTo : "field team");
                case IN_PROGRESS -> "Crew on site";
                case RESOLVED -> "Repaired and checked at night";
                default -> null;
            };
            r.addHistory(st, note, admin, at);
            r.setUpdatedAt(at);
        }
        if (status == ReportStatus.RESOLVED) {
            r.setResolvedAt(end);
            r.setResolutionNote("Repaired and checked at night");
        }
        if (steps == 0) r.setUpdatedAt(created);
        r.setSeverity(category.getSeverity());
        return reports.save(r);
    }

    // ------------------------------------------------------------------ impact history

    private void seedImpactHistory(Corridor c1, Corridor c2, Corridor c3) {
        Instant repairedAt = now.minus(Duration.ofDays(21));
        ImpactMeasurement m = new ImpactMeasurement();
        m.setCorridorId(c1.getId());
        m.setTitle(c1.getName());
        m.setLat(c1.getCenterLat());
        m.setLng(c1.getCenterLng());
        m.setBeforeScore(38);
        m.setAfterScore(78);
        m.setScoreHour(ImpactService.MEASURE_HOUR);
        m.setIntervention("Repaired 6 faulty streetlights (LED retrofit of 8 poles), resurfaced the lane, closed 3 reports");
        m.setBeforeHeadline("Poor lighting + multiple open community reports + low activity → high risk");
        m.setAfterHeadline("Good lighting + emergency help nearby + no open reports → relatively safe");
        m.setMeasuredAt(repairedAt);
        measurements.save(m);
        c1.setCurrentScore(Math.max(c1.getCurrentScore(), 70));

        int[] c1Series = {39, 37, 38, 36, 38, 38, 77, 78, 79};
        int[] c2Series = {34, 33, 33, 31, 32, 30, 29, 30, Math.max(5, c2.getCurrentScore())};
        int[] c3Series = {38, 37, 38, 36, 35, 36, 35, 34, Math.max(5, c3.getCurrentScore())};
        for (int w = 0; w < 9; w++) {
            Instant at = now.minus(Duration.ofDays(56 - w * 7L));
            if (w == 8) at = now.minus(Duration.ofHours(1));
            snapshots.save(new SafetyScoreSnapshot("corridor:" + c1.getId(), c1.getCenterLat(), c1.getCenterLng(), c1Series[w], 22, at));
            snapshots.save(new SafetyScoreSnapshot("corridor:" + c2.getId(), c2.getCenterLat(), c2.getCenterLng(), c2Series[w], 22, at));
            snapshots.save(new SafetyScoreSnapshot("corridor:" + c3.getId(), c3.getCenterLat(), c3.getCenterLng(), c3Series[w], 22, at));
        }
    }

    // ------------------------------------------------------------------ helpers

    private User user(String name, String email, String password, String phone, Role role) {
        return users.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User(name, email, encoder.encode(password), phone, role);
            u.setCreatedAt(now.minus(Duration.ofDays(90)));
            return users.save(u);
        });
    }

    private void guardian(User owner, String name, String phone, String email, String relationship, User linked) {
        GuardianContact g = new GuardianContact();
        g.setOwner(owner);
        g.setName(name);
        g.setPhone(phone);
        g.setEmail(email);
        g.setRelationship(relationship);
        g.setLinkedUser(linked);
        guardians.save(g);
    }

    private void seedNotification(User u, NotificationType type, String title, String message, String link, int daysAgo) {
        Notification n = new Notification();
        n.setRecipient(u);
        n.setType(type);
        n.setTitle(title);
        n.setMessage(message);
        n.setLink(link);
        n.setCreatedAt(now.minus(Duration.ofDays(daysAgo)).minus(Duration.ofMinutes(5)));
        n.setReadFlag(daysAgo > 5);
        notifications.save(n);
    }

    /** Maps a Chennai reference coordinate onto the configured demo centre. */
    private double[] p(double refLat, double refLng) {
        return new double[]{props.demo().centerLat() + (refLat - REF_LAT), props.demo().centerLng() + (refLng - REF_LNG)};
    }

    /** Point at fraction t along the corridor, nudged slightly off the line. */
    private double[] offset(Corridor c, double t) {
        double lat = c.getStartLat() + (c.getEndLat() - c.getStartLat()) * t;
        double lng = c.getStartLng() + (c.getEndLng() - c.getStartLng()) * t;
        return jitter(new double[]{lat, lng}, 25);
    }

    private double[] jitter(double[] pos, double meters) {
        double r = meters * Math.sqrt(rnd.nextDouble());
        double a = rnd.nextDouble() * Math.PI * 2;
        return new double[]{pos[0] + GeoUtils.metersToLatDegrees(r * Math.sin(a)),
                pos[1] + GeoUtils.metersToLngDegrees(r * Math.cos(a), pos[0])};
    }

    private static String nearestZoneName(Collection<CrowdActivityZone> zones, double lat, double lng) {
        CrowdActivityZone best = null;
        double bestD = Double.MAX_VALUE;
        for (CrowdActivityZone z : zones) {
            double d = GeoUtils.haversine(lat, lng, z.getLat(), z.getLng());
            if (d < bestD) {
                bestD = d;
                best = z;
            }
        }
        return best == null ? null : best.getName();
    }

    private static String abbreviate(String s) {
        return s.length() <= 160 ? s : s.substring(0, 159) + "…";
    }
}
