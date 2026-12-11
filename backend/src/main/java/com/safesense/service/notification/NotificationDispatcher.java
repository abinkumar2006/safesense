package com.safesense.service.notification;

import com.safesense.model.Enums.NotificationType;
import com.safesense.model.Role;
import com.safesense.model.User;
import com.safesense.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Fans a message out to every {@link NotificationService} channel that can reach the target. */
@Component
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);

    private final List<NotificationService> channels;
    private final UserRepository users;

    public NotificationDispatcher(List<NotificationService> channels, UserRepository users) {
        this.channels = channels;
        this.users = users;
    }

    public List<NotificationService.Result> dispatch(NotificationService.Target target, NotificationService.Message message) {
        List<NotificationService.Result> results = new ArrayList<>();
        for (NotificationService channel : channels) {
            if (!channel.supports(target)) continue;
            try {
                results.add(channel.send(target, message));
            } catch (RuntimeException e) {
                log.warn("Channel {} failed for {}: {}", channel.channel(), target.name(), e.getMessage());
                results.add(new NotificationService.Result(channel.channel(), false, "Delivery failed: " + e.getMessage()));
            }
        }
        if (results.isEmpty()) {
            results.add(new NotificationService.Result("NONE", false,
                    "Not a registered SAFE SENSE user - share the tracking link with them directly. "
                            + "(SMS/WhatsApp delivery is an extension point.)"));
        }
        return results;
    }

    /** Convenience: in-app notification to one registered user. */
    public void notifyUser(User user, NotificationType type, String title, String body, String link) {
        if (user == null) return;
        dispatch(new NotificationService.Target(user.getFullName(), user.getPhone(), user.getEmail(), user.getId()),
                new NotificationService.Message(type, title, body, link));
    }

    /** Notifies every government (authority) user. */
    public void notifyGovernment(NotificationType type, String title, String body, String link) {
        for (User u : users.findByRole(Role.GOVERNMENT)) {
            notifyUser(u, type, title, body, link);
        }
    }
}
