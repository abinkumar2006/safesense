package com.safesense.service;

import com.safesense.config.AppProperties;
import com.safesense.dto.PersonalDtos.PublicTrackDto;
import com.safesense.dto.PersonalDtos.ShareSessionDto;
import com.safesense.exception.ApiException;
import com.safesense.model.Enums.JourneyStatus;
import com.safesense.model.Enums.NotificationType;
import com.safesense.model.Enums.SharePurpose;
import com.safesense.model.Enums.SosStatus;
import com.safesense.model.LocationPoint;
import com.safesense.model.LocationShareSession;
import com.safesense.model.SleepJourney;
import com.safesense.model.SosAlert;
import com.safesense.model.User;
import com.safesense.repository.*;
import com.safesense.service.notification.NotificationDispatcher;
import com.safesense.service.notification.NotificationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/** Live Location Sharing via public tokenised links (/track/{token}) with auto-expiry. */
@Service
public class ShareService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final LocationShareSessionRepository sessions;
    private final LocationPointRepository points;
    private final UserRepository users;
    private final GuardianContactRepository guardians;
    private final SosAlertRepository sosAlerts;
    private final SleepJourneyRepository journeys;
    private final NotificationDispatcher notifier;
    private final AppProperties props;

    public ShareService(LocationShareSessionRepository sessions, LocationPointRepository points, UserRepository users,
                        GuardianContactRepository guardians, SosAlertRepository sosAlerts,
                        SleepJourneyRepository journeys, NotificationDispatcher notifier, AppProperties props) {
        this.sessions = sessions;
        this.points = points;
        this.users = users;
        this.guardians = guardians;
        this.sosAlerts = sosAlerts;
        this.journeys = journeys;
        this.notifier = notifier;
        this.props = props;
    }

    public String trackingUrl(String token) {
        return props.frontendBase() + "/track/" + token;
    }

    /** Creates a session (used by manual sharing, SOS and journeys). */
    @Transactional
    public LocationShareSession createSession(User user, SharePurpose purpose, Duration duration, Double lat, Double lng) {
        LocationShareSession s = new LocationShareSession();
        s.setUser(user);
        s.setToken(newToken());
        s.setPurpose(purpose);
        s.setActive(true);
        s.setStartedAt(Instant.now());
        s.setExpiresAt(Instant.now().plus(duration));
        sessions.save(s);
        if (lat != null && lng != null) recordPoint(s, lat, lng);
        return s;
    }

    @Transactional
    public ShareSessionDto start(Long userId, Integer durationMinutes, Double lat, Double lng) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        // only one manual share at a time
        for (LocationShareSession old : sessions.findByUserIdAndPurposeAndActiveTrue(userId, SharePurpose.SHARE)) {
            old.setActive(false);
            old.setEndedAt(Instant.now());
        }
        int minutes = durationMinutes == null ? 60 : durationMinutes;
        LocationShareSession s = createSession(user, SharePurpose.SHARE, Duration.ofMinutes(minutes), lat, lng);
        String url = trackingUrl(s.getToken());
        notifier.alertGuardians(user, guardians.findByOwnerIdWithLinkedUser(userId),
                new NotificationService.Message(NotificationType.LIVE_SHARE,
                        user.getFirstName() + " is sharing their live location with you",
                        "Follow along for the next " + minutes + " minutes. The link stops working when sharing ends.",
                        url, user.getFullName(), user.getPhone(), lat, lng, Instant.now()));
        return toDto(s);
    }

    @Transactional
    public ShareSessionDto updateLocation(Long userId, Long sessionId, double lat, double lng) {
        SafetyService.validate(lat, lng);
        LocationShareSession s = sessions.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> ApiException.notFound("Share session"));
        if (!s.isLive()) {
            if (s.isActive()) {
                s.setActive(false);
                s.setEndedAt(s.getExpiresAt());
            }
            throw ApiException.conflict("This share session has ended");
        }
        recordPoint(s, lat, lng);
        return toDto(s);
    }

    /** Updates the session position and stores a breadcrumb at most every ~8 s or 10 m. */
    @Transactional
    public void recordPoint(LocationShareSession s, double lat, double lng) {
        Instant now = Instant.now();
        boolean store = s.getLastLat() == null
                || s.getLastUpdateAt() == null
                || Duration.between(s.getLastUpdateAt(), now).getSeconds() >= 8
                || com.safesense.engine.GeoUtils.haversine(s.getLastLat(), s.getLastLng(), lat, lng) >= 10;
        s.setLastLat(lat);
        s.setLastLng(lng);
        s.setLastUpdateAt(now);
        if (store) points.save(new LocationPoint(s, lat, lng));
    }

    @Transactional
    public ShareSessionDto stop(Long userId, Long sessionId) {
        LocationShareSession s = sessions.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> ApiException.notFound("Share session"));
        if (s.getPurpose() == SharePurpose.SOS
                && sosAlerts.findFirstByUserIdAndStatusOrderByCreatedAtDesc(userId, SosStatus.ACTIVE).isPresent()) {
            throw ApiException.badRequest("Resolve the active SOS to stop this emergency share");
        }
        s.setActive(false);
        s.setEndedAt(Instant.now());
        return toDto(s);
    }

    /** The user's live session, if any (SOS first, then journey, then manual share). */
    @Transactional(readOnly = true)
    public Optional<ShareSessionDto> active(Long userId) {
        return sessions.findByUserIdAndActiveTrueOrderByStartedAtDesc(userId).stream()
                .filter(LocationShareSession::isLive)
                .min((a, b) -> Integer.compare(rank(a.getPurpose()), rank(b.getPurpose())))
                .map(this::toDto);
    }

    @Transactional(readOnly = true)
    public PublicTrackDto publicView(String token) {
        if (token == null || token.length() < 10 || token.length() > 64) throw ApiException.notFound("Tracking link");
        LocationShareSession s = sessions.findByTokenWithUser(token)
                .orElseThrow(() -> ApiException.notFound("Tracking link"));
        boolean expired = Instant.now().isAfter(s.getExpiresAt());
        List<LocationPoint> recent = points.findBySessionIdOrderByRecordedAtDesc(s.getId(), PageRequest.of(0, 300));
        List<double[]> trail = new ArrayList<>(recent.size());
        for (int i = recent.size() - 1; i >= 0; i--) trail.add(new double[]{recent.get(i).getLat(), recent.get(i).getLng()});

        boolean sosActive = false;
        String sosTrigger = null;
        Instant sosAt = null;
        Optional<SosAlert> sos = sosAlerts.findFirstByUserIdAndStatusOrderByCreatedAtDesc(s.getUser().getId(), SosStatus.ACTIVE);
        if (sos.isPresent() && sos.get().getShareSession() != null && sos.get().getShareSession().getId().equals(s.getId())) {
            sosActive = true;
            sosTrigger = sos.get().getTriggerType().name();
            sosAt = sos.get().getCreatedAt();
        }
        String destName = null;
        Double destLat = null;
        Double destLng = null;
        if (s.getPurpose() == SharePurpose.JOURNEY || s.getPurpose() == SharePurpose.SOS) {
            Optional<SleepJourney> j = journeys.findFirstByUserIdOrderByStartedAtDesc(s.getUser().getId());
            if (j.isPresent() && s.getId().equals(j.get().getShareSessionId()) && j.get().getStatus() != JourneyStatus.CANCELLED) {
                destName = j.get().getDestName();
                destLat = j.get().getDestLat();
                destLng = j.get().getDestLng();
            }
        }
        return new PublicTrackDto(s.getUser().getFirstName(), s.getPurpose().name(), s.isLive(), expired,
                s.getStartedAt(), s.getExpiresAt(), s.getLastLat(), s.getLastLng(), s.getLastUpdateAt(), trail,
                sosActive, sosTrigger, sosAt, destName, destLat, destLng);
    }

    /** Auto-expiry: closes sessions past their expiry time. */
    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    @Transactional
    public void expireSessions() {
        for (LocationShareSession s : sessions.findByActiveTrueAndExpiresAtBefore(Instant.now())) {
            s.setActive(false);
            s.setEndedAt(s.getExpiresAt());
        }
    }

    public ShareSessionDto toDto(LocationShareSession s) {
        return new ShareSessionDto(s.getId(), s.getToken(), trackingUrl(s.getToken()), s.getPurpose().name(), s.isLive(),
                s.getStartedAt(), s.getExpiresAt(), s.getLastLat(), s.getLastLng(), s.getLastUpdateAt());
    }

    private static int rank(SharePurpose p) {
        return switch (p) {
            case SOS -> 0;
            case JOURNEY -> 1;
            case SHARE -> 2;
        };
    }

    private static String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
