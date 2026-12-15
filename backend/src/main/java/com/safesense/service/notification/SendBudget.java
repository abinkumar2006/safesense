package com.safesense.service.notification;

import com.safesense.config.AppProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Abuse protection for outside messages (email, Telegram, SMS, WhatsApp): a per-user hourly budget and a
 * daily cap for the whole server, so nobody can use SOS or test alerts to spam people. In-app alerts are
 * never limited.
 */
@Component
public class SendBudget {

    private static final Duration HOUR = Duration.ofHours(1);

    private final int hourlyPerUser;
    private final int daily;
    private final Map<Long, Deque<Instant>> perUser = new ConcurrentHashMap<>();
    private final Map<String, Deque<Instant>> perKey = new ConcurrentHashMap<>();
    private LocalDate day = LocalDate.now(ZoneOffset.UTC);
    private int usedToday;

    public SendBudget(AppProperties props) {
        AppProperties.Notify n = props.notify();
        this.hourlyPerUser = n == null || n.hourlyLimitPerUser() <= 0 ? 40 : n.hourlyLimitPerUser();
        this.daily = n == null || n.dailyLimit() <= 0 ? 280 : n.dailyLimit();
    }

    /** Takes one outside message from the owner's budget; false when the hourly or daily limit is reached. */
    public synchronized boolean tryAcquire(Long ownerId) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (!today.equals(day)) {
            day = today;
            usedToday = 0;
        }
        if (usedToday >= daily) return false;
        if (ownerId != null && !take(perUser.computeIfAbsent(ownerId, k -> new ArrayDeque<>()), hourlyPerUser)) {
            return false;
        }
        usedToday++;
        return true;
    }

    /** A separate small hourly allowance, e.g. test alerts per guardian. */
    public synchronized boolean tryAcquireKey(String key, int perHour) {
        return take(perKey.computeIfAbsent(key, k -> new ArrayDeque<>()), perHour);
    }

    private static boolean take(Deque<Instant> window, int limit) {
        Instant cutoff = Instant.now().minus(HOUR);
        while (!window.isEmpty() && window.peekFirst().isBefore(cutoff)) window.pollFirst();
        if (window.size() >= limit) return false;
        window.addLast(Instant.now());
        return true;
    }
}
