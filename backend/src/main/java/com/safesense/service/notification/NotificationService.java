package com.safesense.service.notification;

import com.safesense.model.Enums.NotificationType;

/**
 * A delivery channel for alerts (in-app feed, SMS, WhatsApp ...).
 *
 * <p><b>EXTENSION POINT - SMS / WhatsApp:</b> to add a real provider, create a Spring {@code @Component}
 * implementing this interface, e.g. {@code TwilioSmsNotificationService} or
 * {@code WhatsAppCloudNotificationService}:
 * <ul>
 *   <li>{@link #channel()} returns "SMS" / "WHATSAPP";</li>
 *   <li>{@link #supports(Target)} returns true when {@code target.phone()} is present;</li>
 *   <li>{@link #send(Target, Message)} calls the provider API with credentials read from the
 *       environment (never hard-coded) and returns a {@link Result}.</li>
 * </ul>
 * {@link NotificationDispatcher} picks up every implementation automatically. SAFE SENSE ships only the
 * in-app channel and never pretends an SMS was sent.
 */
public interface NotificationService {

    /** Channel name shown to users, e.g. "IN_APP". */
    String channel();

    /** Whether this channel can reach the target (e.g. in-app needs a registered user). */
    boolean supports(Target target);

    Result send(Target target, Message message);

    /** Who to notify. userId is set when the recipient is a registered SAFE SENSE user. */
    record Target(String name, String phone, String email, Long userId) { }

    record Message(NotificationType type, String title, String body, String link) { }

    record Result(String channel, boolean delivered, String detail) { }
}
