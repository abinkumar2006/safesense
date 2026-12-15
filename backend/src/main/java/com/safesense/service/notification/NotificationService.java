package com.safesense.service.notification;

import com.safesense.model.Enums.NotificationType;
import com.safesense.model.GuardianContact;
import com.safesense.model.User;

import java.time.Instant;

/**
 * One delivery channel for alerts: the in-app feed, email, Telegram, SMS or WhatsApp.
 *
 * <p>{@link NotificationDispatcher} picks up every Spring bean implementing this interface. An outside
 * channel is switched on by setting its credentials in the environment; until then {@link #configured()}
 * is false and the channel is skipped. SAFE SENSE reports exactly what happened on each channel and never
 * claims a message was sent when it was not.
 */
public interface NotificationService {

    /** Channel code shown to users: IN_APP, EMAIL, TELEGRAM, SMS or WHATSAPP. */
    String channel();

    /** Human name of the provider, e.g. "Brevo" or "Twilio". */
    default String provider() {
        return "";
    }

    /** False only for the in-app feed, which never leaves SAFE SENSE. */
    default boolean external() {
        return true;
    }

    /** Whether the server has the credentials this channel needs. */
    boolean configured();

    /** Whether the target has the address this channel needs (email, phone, linked Telegram chat ...). */
    boolean supports(Target target);

    Result send(Target target, Message message);

    /** Who to notify. userId is set for registered SAFE SENSE users; telegramChatId once they link Telegram. */
    record Target(Long guardianId, String name, String phone, String email, Long userId, Long telegramChatId) {

        public static Target of(GuardianContact g) {
            return new Target(g.getId(), g.getName(), g.getPhone(), g.getEmail(),
                    g.getLinkedUser() != null ? g.getLinkedUser().getId() : null, g.getTelegramChatId());
        }

        public static Target of(User u) {
            return new Target(null, u.getFullName(), u.getPhone(), u.getEmail(), u.getId(), null);
        }
    }

    /**
     * What to say. senderName/senderPhone describe the person the alert is about; lat/lng (optional) is
     * their last known position; link is the live-tracking URL or an in-app path.
     */
    record Message(NotificationType type, String title, String body, String link,
                   String senderName, String senderPhone, Double lat, Double lng, Instant at) {

        public static Message simple(NotificationType type, String title, String body, String link) {
            return new Message(type, title, body, link, null, null, null, null, Instant.now());
        }

        public boolean urgent() {
            return type == NotificationType.SOS_ALERT;
        }

        public boolean hasLocation() {
            return lat != null && lng != null;
        }

        /** The link when it is an absolute http(s) URL that works outside the app. */
        public String absoluteLink() {
            return link != null && (link.startsWith("https://") || link.startsWith("http://")) ? link : null;
        }
    }

    /** Outcome on one channel. status is SENT, FAILED or SKIPPED. */
    record Result(String channel, String status, String detail) {

        public static Result sent(String channel, String detail) {
            return new Result(channel, "SENT", detail);
        }

        public static Result failed(String channel, String detail) {
            return new Result(channel, "FAILED", detail);
        }

        public static Result skipped(String channel, String detail) {
            return new Result(channel, "SKIPPED", detail);
        }

        public boolean delivered() {
            return "SENT".equals(status);
        }
    }
}
