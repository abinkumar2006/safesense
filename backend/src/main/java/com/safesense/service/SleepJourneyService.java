package com.safesense.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.safesense.dto.PersonalDtos.SleepJourneyDto;
import com.safesense.dto.PersonalDtos.SleepStartRequest;
import com.safesense.engine.GeoUtils;
import com.safesense.exception.ApiException;
import com.safesense.model.Enums.JourneyStatus;
import com.safesense.model.Enums.NotificationType;
import com.safesense.model.Enums.SharePurpose;
import com.safesense.model.Enums.SosTrigger;
import com.safesense.model.LocationShareSession;
import com.safesense.model.SleepJourney;
import com.safesense.model.User;
import com.safesense.repository.GuardianContactRepository;
import com.safesense.repository.LocationShareSessionRepository;
import com.safesense.repository.SleepJourneyRepository;
import com.safesense.repository.UserRepository;
import com.safesense.service.notification.NotificationDispatcher;
import com.safesense.service.notification.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Sleep Protection Mode for night travel. A scheduled watchdog issues "Are you awake and safe?" check-ins
 * at the chosen interval; if there is no answer within the response timeout, or a location update is
 * further than the threshold from the expected route, SOS is raised automatically and guardians alerted.
 */
@Service
public class SleepJourneyService {

    private static final Logger log = LoggerFactory.getLogger(SleepJourneyService.class);
    private static final double ARRIVAL_RADIUS_M = 150;
    private static final TypeReference<List<double[]>> ROUTE_TYPE = new TypeReference<>() { };

    private final SleepJourneyRepository journeys;
    private final UserRepository users;
    private final GuardianContactRepository guardians;
    private final LocationShareSessionRepository sessions;
    private final ShareService shareService;
    private final SosService sosService;
    private final RouteService routeService;
    private final SafetyService safety;
    private final NotificationDispatcher notifier;
    private final ObjectMapper mapper;

    public SleepJourneyService(SleepJourneyRepository journeys, UserRepository users, GuardianContactRepository guardians,
                               LocationShareSessionRepository sessions, ShareService shareService, SosService sosService,
                               RouteService routeService, SafetyService safety, NotificationDispatcher notifier,
                               ObjectMapper mapper) {
        this.journeys = journeys;
        this.users = users;
        this.guardians = guardians;
        this.sessions = sessions;
        this.shareService = shareService;
        this.sosService = sosService;
        this.routeService = routeService;
        this.safety = safety;
        this.notifier = notifier;
        this.mapper = mapper;
    }

    @Transactional
    public SleepJourneyDto start(Long userId, SleepStartRequest req) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        Instant now = Instant.now();
        if (!req.expectedArrival().isAfter(now)) throw ApiException.badRequest("Expected arrival must be in the future");
        if (req.expectedArrival().isAfter(now.plus(Duration.ofHours(12)))) {
            throw ApiException.badRequest("Expected arrival must be within the next 12 hours");
        }
        for (SleepJourney old : journeys.findByUserIdAndStatus(userId, JourneyStatus.ACTIVE)) {
            old.setStatus(JourneyStatus.CANCELLED);
            old.setEndedAt(now);
        }
        double[] o = {req.origin().lat(), req.origin().lng()};
        double[] d = {req.destination().lat(), req.destination().lng()};
        if (GeoUtils.haversine(o, d) < 200) throw ApiException.badRequest("Destination is too close to your current location");
        List<double[]> route = routeService.expectedRoute(o, d);

        Duration shareFor = Duration.between(now, req.expectedArrival()).plus(Duration.ofHours(2));
        LocationShareSession session = shareService.createSession(user, SharePurpose.JOURNEY, shareFor, o[0], o[1]);

        SleepJourney j = new SleepJourney();
        j.setUser(user);
        j.setOriginLat(o[0]);
        j.setOriginLng(o[1]);
        j.setDestLat(d[0]);
        j.setDestLng(d[1]);
        j.setDestName(req.destination().label() != null && !req.destination().label().isBlank()
                ? trim(req.destination().label(), 200) : "Destination");
        j.setRouteJson(writeRoute(route));
        j.setExpectedArrival(req.expectedArrival());
        j.setCheckInIntervalSec(req.checkInIntervalSec() == null ? 600 : req.checkInIntervalSec());
        j.setResponseTimeoutSec(req.responseTimeoutSec() == null ? 120 : req.responseTimeoutSec());
        j.setDeviationThresholdM(req.deviationThresholdM() == null ? 500 : req.deviationThresholdM());
        j.setLastCheckInAt(now);
        j.setLastLat(o[0]);
        j.setLastLng(o[1]);
        j.setLastLocationAt(now);
        j.setLastDeviationM(0.0);
        j.setShareSessionId(session.getId());
        j.setShareToken(session.getToken());
        j.setStartedAt(now);
        journeys.save(j);

        String url = shareService.trackingUrl(session.getToken());
        String eta = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).withZone(safety.zone()).format(req.expectedArrival());
        notifier.alertGuardians(user, guardians.findByOwnerIdWithLinkedUser(userId),
                new NotificationService.Message(NotificationType.JOURNEY,
                        user.getFirstName() + " started a night journey",
                        "Heading to " + j.getDestName() + ", expected by " + eta + ". Sleep Protection is on: "
                                + "if they stop answering safety check-ins or leave the route, you'll get an SOS alert.",
                        url, user.getFullName(), user.getPhone(), o[0], o[1], now));
        return toDto(j, route);
    }

    @Transactional
    public SleepJourneyDto checkIn(Long userId, Long id) {
        SleepJourney j = owned(userId, id);
        if (j.getStatus() != JourneyStatus.ACTIVE) throw ApiException.badRequest("This journey is no longer active");
        j.setLastCheckInAt(Instant.now());
        j.setPendingCheckSince(null);
        return toDto(j, null);
    }

    /** Location update: forwards to the live share and runs the deviation and arrival checks. */
    @Transactional
    public SleepJourneyDto location(Long userId, Long id, double lat, double lng) {
        SafetyService.validate(lat, lng);
        SleepJourney j = owned(userId, id);
        if (j.getStatus() != JourneyStatus.ACTIVE && j.getStatus() != JourneyStatus.ALERTED) {
            throw ApiException.badRequest("This journey has ended");
        }
        Instant now = Instant.now();
        j.setLastLat(lat);
        j.setLastLng(lng);
        j.setLastLocationAt(now);
        LocationShareSession session = j.getShareSessionId() == null ? null : sessions.findById(j.getShareSessionId()).orElse(null);
        if (session != null && session.isLive()) shareService.recordPoint(session, lat, lng);

        List<double[]> route = readRoute(j.getRouteJson());
        double deviation = GeoUtils.pointToPolyline(new double[]{lat, lng}, route);
        j.setLastDeviationM((double) Math.round(deviation));

        if (j.getStatus() == JourneyStatus.ACTIVE) {
            if (GeoUtils.haversine(lat, lng, j.getDestLat(), j.getDestLng()) <= ARRIVAL_RADIUS_M) {
                complete(j, j.getUser().getFirstName() + " arrived safely at " + j.getDestName());
            } else if (deviation > j.getDeviationThresholdM()) {
                alert(j, SosTrigger.ROUTE_DEVIATION, String.format(Locale.ROOT,
                        "Route deviation: %.0f m away from the expected route (limit %d m).", deviation, j.getDeviationThresholdM()));
            }
        }
        return toDto(j, route);
    }

    @Transactional
    public SleepJourneyDto end(Long userId, Long id) {
        SleepJourney j = owned(userId, id);
        if (j.getStatus() == JourneyStatus.ACTIVE) complete(j, j.getUser().getFirstName() + " ended their night journey");
        else if (j.getEndedAt() == null) j.setEndedAt(Instant.now());
        return toDto(j, null);
    }

    @Transactional(readOnly = true)
    public Optional<SleepJourneyDto> active(Long userId) {
        return journeys.findFirstByUserIdOrderByStartedAtDesc(userId)
                .filter(j -> j.getStatus() == JourneyStatus.ACTIVE
                        || (j.getStatus() == JourneyStatus.ALERTED && j.getEndedAt() == null))
                .map(j -> toDto(j, null));
    }

    /**
     * Watchdog: issues check-ins when due (or when the expected arrival has passed) and escalates to SOS when a
     * pending check-in is not answered within the response timeout.
     */
    @Scheduled(fixedDelayString = "${app.sleep.watchdog-ms:15000}", initialDelay = 20_000)
    @Transactional
    public void watchdog() {
        Instant now = Instant.now();
        for (SleepJourney j : journeys.findByStatusWithUser(JourneyStatus.ACTIVE)) {
            try {
                if (j.getPendingCheckSince() != null) {
                    long waited = Duration.between(j.getPendingCheckSince(), now).getSeconds();
                    if (waited >= j.getResponseTimeoutSec()) {
                        alert(j, SosTrigger.SLEEP_NO_RESPONSE, "No response to a safety check-in for "
                                + humanSeconds(j.getResponseTimeoutSec()) + ".");
                    }
                    continue;
                }
                long since = Duration.between(j.getLastCheckInAt(), now).getSeconds();
                boolean due = since >= j.getCheckInIntervalSec();
                boolean overdue = now.isAfter(j.getExpectedArrival().plus(Duration.ofMinutes(10)))
                        && since >= Math.min(300, j.getCheckInIntervalSec());
                if (due || overdue) {
                    j.setPendingCheckSince(now);
                    notifier.notifyUser(j.getUser(), NotificationType.SLEEP_CHECK, "Are you awake and safe?",
                            (overdue ? "You were expected to arrive by now. " : "")
                                    + "Tap \"I'm safe\" within " + humanSeconds(j.getResponseTimeoutSec())
                                    + " or your guardians will be alerted.", "/app/journey");
                }
            } catch (RuntimeException e) {
                log.warn("Sleep watchdog failed for journey {}: {}", j.getId(), e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ internals

    private void alert(SleepJourney j, SosTrigger trigger, String reason) {
        LocationShareSession session = j.getShareSessionId() == null ? null : sessions.findById(j.getShareSessionId()).orElse(null);
        double lat = j.getLastLat() != null ? j.getLastLat() : j.getOriginLat();
        double lng = j.getLastLng() != null ? j.getLastLng() : j.getOriginLng();
        var sos = sosService.raise(j.getUser(), lat, lng, null, trigger, reason + " Journey to " + j.getDestName() + ".", session);
        j.setStatus(JourneyStatus.ALERTED);
        j.setPendingCheckSince(null);
        j.setAlertReason(reason);
        j.setSosAlertId(sos.id());
        log.info("Sleep Protection raised SOS for journey {}: {}", j.getId(), reason);
    }

    private void complete(SleepJourney j, String message) {
        j.setStatus(JourneyStatus.COMPLETED);
        j.setEndedAt(Instant.now());
        j.setPendingCheckSince(null);
        if (j.getShareSessionId() != null) {
            sessions.findById(j.getShareSessionId()).ifPresent(s -> {
                if (s.getPurpose() == SharePurpose.JOURNEY) {
                    s.setActive(false);
                    s.setEndedAt(Instant.now());
                }
            });
        }
        User u = j.getUser();
        notifier.alertGuardians(u, guardians.findByOwnerIdWithLinkedUser(u.getId()),
                new NotificationService.Message(NotificationType.JOURNEY, message,
                        "Sleep Protection journey to " + j.getDestName() + " finished.",
                        null, u.getFullName(), null, null, null, Instant.now()));
    }

    private SleepJourney owned(Long userId, Long id) {
        return journeys.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("Journey"));
    }

    private SleepJourneyDto toDto(SleepJourney j, List<double[]> route) {
        List<double[]> r = route != null ? route : readRoute(j.getRouteJson());
        Instant next = j.getStatus() == JourneyStatus.ACTIVE && j.getPendingCheckSince() == null && j.getLastCheckInAt() != null
                ? j.getLastCheckInAt().plusSeconds(j.getCheckInIntervalSec()) : null;
        Instant deadline = j.getPendingCheckSince() != null ? j.getPendingCheckSince().plusSeconds(j.getResponseTimeoutSec()) : null;
        return new SleepJourneyDto(j.getId(), j.getStatus().name(), j.getOriginLat(), j.getOriginLng(), j.getDestLat(),
                j.getDestLng(), j.getDestName(), r, j.getExpectedArrival(), j.getCheckInIntervalSec(),
                j.getResponseTimeoutSec(), j.getDeviationThresholdM(), j.getLastCheckInAt(), next,
                j.getPendingCheckSince(), deadline, j.getLastLat(), j.getLastLng(), j.getLastDeviationM(),
                j.getShareToken() != null ? shareService.trackingUrl(j.getShareToken()) : null,
                j.getShareSessionId(), j.getAlertReason(), j.getSosAlertId(), j.getStartedAt(), j.getEndedAt());
    }

    private String writeRoute(List<double[]> route) {
        try {
            List<double[]> rounded = route.stream().map(p -> new double[]{GeoUtils.round6(p[0]), GeoUtils.round6(p[1])}).toList();
            return mapper.writeValueAsString(rounded);
        } catch (Exception e) {
            throw new IllegalStateException("Could not serialise route", e);
        }
    }

    private List<double[]> readRoute(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return mapper.readValue(json, ROUTE_TYPE);
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String humanSeconds(int seconds) {
        if (seconds < 120) return seconds + " seconds";
        return (seconds / 60) + " minutes";
    }

    private static String trim(String s, int max) {
        return s.length() <= max ? s.trim() : s.substring(0, max).trim();
    }
}
