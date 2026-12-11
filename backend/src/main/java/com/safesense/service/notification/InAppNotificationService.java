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
            n.setMessage(truncate(message.body(), 1000));
            n.setLink(truncate(message.link(), 500));
            notifications.save(n);
            return new Result(channel(), true, "Delivered to " + user.getFirstName() + "'s SAFE SENSE feed");
        }).orElseGet(() -> new Result(channel(), false, "Recipient account not found"));
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
