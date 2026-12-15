package com.safesense.service.notification;

import com.safesense.model.Notification;
import com.safesense.repository.NotificationRepository;
import com.safesense.repository.UserRepository;
import org.springframework.stereotype.Service;

/** Stores the alert in the recipient's in-app notification feed. */
@Service
public class InAppNotificationService implements NotificationService {

    private final NotificationRepository notifications;
    private final UserRepository users;

    public InAppNotificationService(NotificationRepository notifications, UserRepository users) {
        this.notifications = notifications;
        this.users = users;
    }

    @Override
    public String channel() {
        return "IN_APP";
    }

    @Override
    public String provider() {
        return "SAFE SENSE";
    }

    @Override
    public boolean external() {
        return false;
    }

    @Override
    public boolean configured() {
        return true;
    }

    @Override
    public boolean supports(Target target) {
        return target != null && target.userId() != null;
    }

    @Override
    public Result send(Target target, Message message) {
        return users.findById(target.userId()).map(user -> {
            Notification n = new Notification();
            n.setRecipient(user);
            n.setType(message.type());
            n.setTitle(truncate(message.title(), 160));
            n.setMessage(truncate(body(message), 1000));
            n.setLink(truncate(message.link(), 500));
            notifications.save(n);
            return Result.sent(channel(), "In " + user.getFirstName() + "'s SAFE SENSE notifications");
        }).orElseGet(() -> Result.failed(channel(), "Recipient account not found"));
    }

    /** SOS alerts also carry the last position and the person's phone number. */
    private static String body(Message m) {
        StringBuilder sb = new StringBuilder(m.body() == null ? "" : m.body().trim());
        if (m.urgent()) {
            if (m.hasLocation()) {
                sb.append(String.format(java.util.Locale.ROOT, " Last location: %.5f, %.5f.", m.lat(), m.lng()));
            }
            if (m.senderPhone() != null && !m.senderPhone().isBlank()) sb.append(" Call: ").append(m.senderPhone().trim()).append('.');
        }
        return sb.toString().trim();
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
