package com.safesense.service;

import com.safesense.dto.PersonalDtos.DeliveryDto;
import com.safesense.dto.PersonalDtos.SosAlertDto;
import com.safesense.dto.PersonalDtos.SosRequest;
import com.safesense.exception.ApiException;
import com.safesense.model.Enums.NotificationType;
import com.safesense.model.Enums.SharePurpose;
import com.safesense.model.Enums.SosStatus;
import com.safesense.model.Enums.SosTrigger;
import com.safesense.model.GuardianContact;
import com.safesense.model.LocationShareSession;
import com.safesense.model.SosAlert;
import com.safesense.model.User;
import com.safesense.repository.GuardianContactRepository;
import com.safesense.repository.SosAlertRepository;
import com.safesense.repository.UserRepository;
import com.safesense.service.notification.NotificationDispatcher;
import com.safesense.service.notification.NotificationService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** SOS Emergency: captures location, opens an emergency tracking link and alerts the Guardian Circle. */
@Service
public class SosService {

    private final SosAlertRepository alerts;
    private final UserRepository users;
    private final GuardianContactRepository guardians;
    private final ShareService shareService;
    private final NotificationDispatcher dispatcher;

    public SosService(SosAlertRepository alerts, UserRepository users, GuardianContactRepository guardians,
                      ShareService shareService, NotificationDispatcher dispatcher) {
        this.alerts = alerts;
        this.users = users;
        this.guardians = guardians;
        this.shareService = shareService;
        this.dispatcher = dispatcher;
    }

    @Transactional
    public SosAlertDto trigger(Long userId, SosRequest req) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        SosTrigger trigger = req.trigger() == null ? SosTrigger.MANUAL : req.trigger();
        if (trigger == SosTrigger.SLEEP_NO_RESPONSE || trigger == SosTrigger.ROUTE_DEVIATION) {
            throw ApiException.badRequest("This trigger type is raised by Sleep Protection Mode automatically");
        }
        return raise(user, req.lat(), req.lng(), req.accuracyM(), trigger, req.message(), null);
    }

    /**
     * Creates (or refreshes) an SOS for the user and notifies every guardian.
     * Re-uses an existing live share session (e.g. a journey) when one is passed in.
     */
    @Transactional
    public SosAlertDto raise(User user, double lat, double lng, Double accuracyM, SosTrigger trigger, String message,
                             LocationShareSession existingSession) {
        SafetyService.validate(lat, lng);
        Optional<SosAlert> active = alerts.findFirstByUserIdAndStatusOrderByCreatedAtDesc(user.getId(), SosStatus.ACTIVE);
        if (active.isPresent()) {
            // already in an emergency: update the position instead of spamming guardians
            SosAlert a = active.get();
            a.setLat(lat);
            a.setLng(lng);
            if (a.getShareSession() != null && a.getShareSession().isLive()) {
                shareService.recordPoint(a.getShareSession(), lat, lng);
            }
            return toDto(a, List.of());
        }

        LocationShareSession session = existingSession;
        if (session == null || !session.isLive()) {
            session = shareService.createSession(user, SharePurpose.SOS, Duration.ofHours(2), lat, lng);
        } else {
            session.setExpiresAt(Instant.now().plus(Duration.ofHours(2)));
            shareService.recordPoint(session, lat, lng);
        }

        SosAlert alert = new SosAlert();
        alert.setUser(user);
        alert.setLat(lat);
        alert.setLng(lng);
        alert.setAccuracyM(accuracyM);
        alert.setTriggerType(trigger);
        alert.setMessage(message == null || message.isBlank() ? defaultMessage(trigger) : message.trim());
        alert.setShareSession(session);
        alerts.save(alert);

        String url = shareService.trackingUrl(session.getToken());
        String title = "SOS: " + user.getFirstName() + " needs help";
        String body = alert.getMessage() + String.format(Locale.ROOT, " Last location: %.5f, %.5f.", lat, lng);

        List<DeliveryDto> deliveries = new ArrayList<>();
        int delivered = 0;
        for (GuardianContact g : guardians.findByOwnerIdWithLinkedUser(user.getId())) {
            Long linkedId = g.getLinkedUser() != null ? g.getLinkedUser().getId() : null;
            List<NotificationService.Result> results = dispatcher.dispatch(
                    new NotificationService.Target(g.getName(), g.getPhone(), g.getEmail(), linkedId),
                    new NotificationService.Message(NotificationType.SOS_ALERT, title, body, url));
            boolean any = false;
            for (NotificationService.Result r : results) {
                deliveries.add(new DeliveryDto(g.getName(), r.channel(), r.delivered(), r.detail()));
                any |= r.delivered();
            }
            if (any) delivered++;
        }
        alert.setNotifiedCount(delivered);
        dispatcher.notifyUser(user, NotificationType.SOS_ALERT, "SOS sent",
                delivered + " guardian" + (delivered == 1 ? "" : "s") + " notified in-app. Share your tracking link with anyone else.",
                url);
        return toDto(alert, deliveries);
    }

    @Transactional
    public SosAlertDto resolve(Long userId, Long id) {
        SosAlert a = alerts.findByIdAndUserId(id, userId).orElseThrow(() -> ApiException.notFound("SOS alert"));
        if (a.getStatus() == SosStatus.RESOLVED) return toDto(a, List.of());
        a.setStatus(SosStatus.RESOLVED);
        a.setResolvedAt(Instant.now());
        LocationShareSession s = a.getShareSession();
        if (s != null && s.getPurpose() == SharePurpose.SOS) {
            s.setActive(false);
            s.setEndedAt(Instant.now());
        }
        User user = a.getUser();
        for (GuardianContact g : guardians.findByOwnerIdWithLinkedUser(userId)) {
            if (g.getLinkedUser() != null) {
                dispatcher.notifyUser(g.getLinkedUser(), NotificationType.SOS_RESOLVED,
                        user.getFirstName() + " is safe",
                        user.getFirstName() + " marked the SOS as resolved.", null);
            }
        }
        return toDto(a, List.of());
    }

    @Transactional(readOnly = true)
    public List<SosAlertDto> mine(Long userId) {
        return alerts.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 20)).stream()
                .map(a -> toDto(a, List.of())).toList();
    }

    SosAlertDto toDto(SosAlert a, List<DeliveryDto> deliveries) {
        LocationShareSession s = a.getShareSession();
        return new SosAlertDto(a.getId(), a.getStatus().name(), a.getTriggerType().name(), a.getLat(), a.getLng(),
                a.getMessage(), a.getCreatedAt(), a.getResolvedAt(),
                s != null ? s.getToken() : null,
                s != null ? shareService.trackingUrl(s.getToken()) : null,
                s != null ? s.getId() : null,
                a.getNotifiedCount(), deliveries);
    }

    private static String defaultMessage(SosTrigger trigger) {
        return switch (trigger) {
            case MANUAL -> "Emergency SOS triggered from the SAFE SENSE app.";
            case VOICE -> "SOS triggered by Voice Guardian (safe word heard).";
            case SLEEP_NO_RESPONSE -> "No response to a Sleep Protection safety check-in.";
            case ROUTE_DEVIATION -> "The journey deviated from the expected route.";
        };
    }
}
