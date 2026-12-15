package com.safesense.service.notification;

import com.safesense.config.AppProperties;
import com.safesense.config.DemoAccounts;
import com.safesense.dto.PersonalDtos.ChannelStatusDto;
import com.safesense.dto.PersonalDtos.DeliveryDto;
import com.safesense.model.Enums.NotificationType;
import com.safesense.model.GuardianContact;
import com.safesense.model.Role;
import com.safesense.model.User;
import com.safesense.repository.UserRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Sends alerts. {@link #alertGuardians} reaches a user's Guardian Circle on every channel that can get
 * through - in-app, Telegram, email, WhatsApp and SMS - sending outside messages in parallel so an SOS is
 * not slowed down by one slow provider, and reports the outcome per guardian and channel.
 * {@link #notifyUser} and {@link #notifyGovernment} only write to the in-app feed.
 */
@Component
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);
    private static final List<String> ORDER = List.of("IN_APP", "TELEGRAM", "EMAIL", "WHATSAPP", "SMS");

    private final List<NotificationService> channels;
    private final InAppNotificationService inApp;
    private final TelegramBot telegram;
    private final UserRepository users;
    private final SendBudget budget;
    private final AppProperties props;
    private final ExecutorService pool = Executors.newFixedThreadPool(8, r -> {
        Thread t = new Thread(r, "alert-sender");
        t.setDaemon(true);
        return t;
    });

    public NotificationDispatcher(List<NotificationService> channels, InAppNotificationService inApp, TelegramBot telegram,
                                  UserRepository users, SendBudget budget, AppProperties props) {
        this.channels = channels.stream()
                .sorted(Comparator.comparingInt(c -> ORDER.indexOf(c.channel()) < 0 ? 99 : ORDER.indexOf(c.channel())))
                .toList();
        this.inApp = inApp;
        this.telegram = telegram;
        this.users = users;
        this.budget = budget;
        this.props = props;
    }

    @PreDestroy
    void shutdown() {
        pool.shutdownNow();
    }

    /** In-app notification to one registered user. */
    public void notifyUser(User user, NotificationType type, String title, String body, String link) {
        if (user == null) return;
        try {
            inApp.send(NotificationService.Target.of(user), NotificationService.Message.simple(type, title, body, link));
        } catch (RuntimeException e) {
            log.warn("In-app notification for user {} failed: {}", user.getId(), e.getMessage());
        }
    }

    /** In-app notification to every government (authority) user. */
    public void notifyGovernment(NotificationType type, String title, String body, String link) {
        for (User u : users.findByRole(Role.GOVERNMENT)) {
            notifyUser(u, type, title, body, link);
        }
    }

    /**
     * Alerts every guardian on every channel that can reach them and returns one line per guardian and
     * channel (SENT, FAILED or SKIPPED with the reason), in guardian order.
     */
    public List<DeliveryDto> alertGuardians(User owner, List<GuardianContact> guardians, NotificationService.Message message) {
        boolean demo = DemoAccounts.isDemo(owner);
        List<Slot> slots = new ArrayList<>();
        for (GuardianContact g : guardians) {
            NotificationService.Target target = NotificationService.Target.of(g);
            int before = slots.size();
            for (NotificationService ch : channels) {
                String code = ch.channel();
                if (!ch.external()) {
                    if (ch.supports(target)) slots.add(Slot.now(g, safeSend(ch, target, message)));
                    continue;
                }
                if (!ch.configured()) {
                    if ("EMAIL".equals(code) && target.email() != null) {
                        slots.add(Slot.now(g, NotificationService.Result.skipped(code, "Email alerts are not switched on for this server yet")));
                    }
                    continue;
                }
                if (!ch.supports(target)) {
                    if ("TELEGRAM".equals(code)) {
                        slots.add(Slot.now(g, NotificationService.Result.skipped(code,
                                "Not connected yet - send them your Telegram invite from Guardian Circle")));
                    }
                    continue;
                }
                if (demo) {
                    slots.add(Slot.now(g, NotificationService.Result.skipped(code,
                            "Shared demo account: real messages are only sent from your own account")));
                    continue;
                }
                if (!budget.tryAcquire(owner.getId())) {
                    slots.add(Slot.now(g, NotificationService.Result.skipped(code,
                            "Alert limit reached for now - try again later or call them")));
                    continue;
                }
                slots.add(Slot.later(g, code, CompletableFuture.supplyAsync(() -> safeSend(ch, target, message), pool)));
            }
            if (slots.size() == before) {
                slots.add(Slot.now(g, NotificationService.Result.skipped("NONE",
                        "No automatic channel can reach them yet - text or call them from your phone")));
            }
        }

        List<DeliveryDto> out = new ArrayList<>(slots.size());
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        for (Slot s : slots) {
            NotificationService.Result r = s.result;
            if (r == null) {
                try {
                    r = s.future.get(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                } catch (TimeoutException e) {
                    r = NotificationService.Result.failed(s.channel, "The provider did not answer in time");
                } catch (Exception e) {
                    r = NotificationService.Result.failed(s.channel, "Delivery failed");
                }
            }
            GuardianContact g = s.guardian;
            out.add(new DeliveryDto(g.getId(), g.getName(), g.getPhone(), r.channel(), r.status(), r.delivered(), r.detail()));
        }
        long sent = out.stream().filter(DeliveryDto::delivered).count();
        log.info("{} for user {}: {} guardian(s), {} message(s) delivered", message.type(), owner.getId(), guardians.size(), sent);
        return out;
    }

    /** What each channel can do on this server, for the Guardian Circle page. */
    public List<ChannelStatusDto> channelStatus() {
        List<ChannelStatusDto> list = new ArrayList<>();
        for (NotificationService ch : channels) {
            String code = ch.channel();
            boolean configured = ch.configured();
            boolean ready = configured && (!"TELEGRAM".equals(code) || telegram.ready());
            String detail = switch (code) {
                case "IN_APP" -> "Guardians who have a SAFE SENSE account";
                case "TELEGRAM" -> ready ? "@" + telegram.username() + " - guardians connect with their invite link"
                        : configured ? "Bot token set, but Telegram did not accept it yet"
                        + (telegram.lastError() != null ? ": " + telegram.lastError() : "")
                        : "Not set up: add TELEGRAM_BOT_TOKEN";
                case "EMAIL" -> configured ? "Sent with " + ch.provider() : "Not set up: add BREVO_API_KEY and MAIL_FROM";
                case "SMS" -> configured ? "Text messages with Twilio" : "Optional: add Twilio settings";
                case "WHATSAPP" -> configured ? "WhatsApp with Twilio" : "Optional: add Twilio settings";
                default -> ch.provider();
            };
            list.add(new ChannelStatusDto(code, ch.provider(), configured, ready, detail));
        }
        return list;
    }

    public String defaultCountryCode() {
        return props.alerts() == null || props.alerts().defaultCountryCode() == null ? "91" : props.alerts().defaultCountryCode();
    }

    private static NotificationService.Result safeSend(NotificationService ch, NotificationService.Target t,
                                                       NotificationService.Message m) {
        try {
            return ch.send(t, m);
        } catch (RuntimeException e) {
            log.warn("{} alert to {} failed: {}", ch.channel(), t.name(), e.getMessage());
            return NotificationService.Result.failed(ch.channel(), ch.channel().charAt(0)
                    + ch.channel().substring(1).toLowerCase() + " not sent: " + e.getMessage());
        }
    }

    private record Slot(GuardianContact guardian, String channel, NotificationService.Result result,
                        CompletableFuture<NotificationService.Result> future) {
        static Slot now(GuardianContact g, NotificationService.Result r) {
            return new Slot(g, r.channel(), r, null);
        }

        static Slot later(GuardianContact g, String channel, CompletableFuture<NotificationService.Result> f) {
            return new Slot(g, channel, null, f);
        }
    }
}
