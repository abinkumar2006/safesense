package com.safesense.service;

import com.safesense.config.DemoAccounts;
import com.safesense.dto.PersonalDtos.DeliveryDto;
import com.safesense.dto.PersonalDtos.GuardianDto;
import com.safesense.dto.PersonalDtos.GuardianRequest;
import com.safesense.dto.PersonalDtos.NotifyChannelsDto;
import com.safesense.dto.PersonalDtos.TelegramInviteDto;
import com.safesense.exception.ApiException;
import com.safesense.model.Enums.NotificationType;
import com.safesense.model.GuardianContact;
import com.safesense.model.User;
import com.safesense.repository.GuardianContactRepository;
import com.safesense.repository.UserRepository;
import com.safesense.service.notification.NotificationDispatcher;
import com.safesense.service.notification.NotificationService;
import com.safesense.service.notification.PhoneNumbers;
import com.safesense.service.notification.SendBudget;
import com.safesense.service.notification.TelegramBot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/** Guardian Circle: trusted contacts who are alerted on SOS and can follow live location. */
@Service
public class GuardianService {

    private static final int MAX_GUARDIANS = 10;
    private static final int TESTS_PER_GUARDIAN_PER_HOUR = 3;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GuardianContactRepository guardians;
    private final UserRepository users;
    private final NotificationDispatcher dispatcher;
    private final TelegramBot telegram;
    private final SendBudget budget;

    public GuardianService(GuardianContactRepository guardians, UserRepository users, NotificationDispatcher dispatcher,
                           TelegramBot telegram, SendBudget budget) {
        this.guardians = guardians;
        this.users = users;
        this.dispatcher = dispatcher;
        this.telegram = telegram;
        this.budget = budget;
    }

    @Transactional(readOnly = true)
    public List<GuardianDto> list(Long ownerId) {
        return guardians.findByOwnerIdWithLinkedUser(ownerId).stream().map(GuardianService::toDto).toList();
    }

    @Transactional
    public GuardianDto add(Long ownerId, GuardianRequest req) {
        String rawPhone = blankToNull(req.phone());
        String phone = rawPhone == null ? null : PhoneNumbers.toE164(rawPhone, dispatcher.defaultCountryCode());
        if (rawPhone != null && phone == null) {
            throw ApiException.badRequest("That phone number doesn't look right. Include the country code, e.g. +91 98400 12345");
        }
        String email = req.email() == null || req.email().isBlank() ? null : req.email().trim().toLowerCase(Locale.ROOT);
        if (phone == null && email == null) {
            throw ApiException.badRequest("Add a phone number or an email so the guardian can be reached");
        }
        if (guardians.countByOwnerId(ownerId) >= MAX_GUARDIANS) {
            throw ApiException.badRequest("A Guardian Circle can have at most " + MAX_GUARDIANS + " people");
        }
        User owner = users.findById(ownerId).orElseThrow(() -> ApiException.notFound("User"));
        if (email != null && email.equalsIgnoreCase(owner.getEmail())) {
            throw ApiException.badRequest("You can't add yourself as a guardian");
        }
        GuardianContact g = new GuardianContact();
        g.setOwner(owner);
        g.setName(req.name().trim());
        g.setPhone(phone);
        g.setEmail(email);
        g.setRelationship(blankToNull(req.relationship()));
        if (email != null) users.findByEmailIgnoreCase(email).ifPresent(g::setLinkedUser);
        guardians.save(g);
        return toDto(g);
    }

    @Transactional
    public void remove(Long ownerId, Long id) {
        GuardianContact g = guardians.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> ApiException.notFound("Guardian"));
        guardians.delete(g);
    }

    /** Alert channels available on this server, and whether this is the shared demo account. */
    @Transactional(readOnly = true)
    public NotifyChannelsDto channels(Long ownerId) {
        User owner = users.findById(ownerId).orElseThrow(() -> ApiException.notFound("User"));
        return new NotifyChannelsDto(DemoAccounts.isDemo(owner), dispatcher.defaultCountryCode(), dispatcher.channelStatus());
    }

    /** The guardian's personal Telegram invite link (created on first use). */
    @Transactional
    public TelegramInviteDto telegramInvite(Long ownerId, Long id) {
        if (!telegram.configured()) {
            throw ApiException.badRequest("Telegram alerts are not set up on this server yet (TELEGRAM_BOT_TOKEN)");
        }
        if (!telegram.ready()) {
            throw ApiException.badRequest("The Telegram bot is starting or its token was rejected. Try again in a minute.");
        }
        GuardianContact g = guardians.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> ApiException.notFound("Guardian"));
        if (g.getTelegramLinkCode() == null) g.setTelegramLinkCode(newCode());
        String url = telegram.inviteUrl(g.getTelegramLinkCode());
        String owner = g.getOwner().getFirstName();
        String text = "Hi " + firstWord(g.getName()) + ", I've added you to my Guardian Circle on SAFE SENSE. "
                + "Please open this link and press Start, so you get my SOS alerts and live location on Telegram: " + url
                + " - " + owner;
        return new TelegramInviteDto(url, telegram.username(), text, g.getTelegramChatId() != null);
    }

    /** Sends a clearly-labelled test alert to one guardian on every channel that can reach them. */
    @Transactional
    public List<DeliveryDto> sendTest(Long ownerId, Long id) {
        GuardianContact g = guardians.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> ApiException.notFound("Guardian"));
        if (!budget.tryAcquireKey("test:" + id, TESTS_PER_GUARDIAN_PER_HOUR)) {
            throw ApiException.badRequest("You've sent " + TESTS_PER_GUARDIAN_PER_HOUR
                    + " test alerts to " + g.getName() + " in the last hour. Try again later.");
        }
        User owner = g.getOwner();
        NotificationService.Message msg = new NotificationService.Message(NotificationType.SYSTEM,
                "Test alert from " + owner.getFirstName(),
                "This is only a test - " + owner.getFullName() + " is checking that SAFE SENSE alerts reach you. "
                        + "No action is needed. In a real emergency you'd get their live location here.",
                null, owner.getFullName(), owner.getPhone(), null, null, Instant.now());
        return dispatcher.alertGuardians(owner, List.of(g), msg);
    }

    static GuardianDto toDto(GuardianContact g) {
        return new GuardianDto(g.getId(), g.getName(), g.getPhone(), g.getEmail(), g.getRelationship(),
                g.getLinkedUser() != null, g.getCreatedAt(), g.getTelegramChatId() != null);
    }

    private static String newCode() {
        byte[] b = new byte[18];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String firstWord(String name) {
        if (name == null || name.isBlank()) return "there";
        String t = name.trim();
        int sp = t.indexOf(' ');
        return sp > 0 ? t.substring(0, sp) : t;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
