package com.safesense.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.safesense.dto.PersonalDtos.ChannelStatusDto;
import com.safesense.service.notification.NotificationDispatcher;
import com.safesense.service.notification.TelegramBot;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Public endpoints for the alert channels: the Telegram webhook and a credential-free status check. */
@RestController
@RequestMapping("/api/public")
@Tag(name = "Alert channels", description = "Telegram webhook and alert channel status")
public class PublicNotifyController {

    private final TelegramBot telegram;
    private final NotificationDispatcher dispatcher;

    public PublicNotifyController(TelegramBot telegram, NotificationDispatcher dispatcher) {
        this.telegram = telegram;
        this.dispatcher = dispatcher;
    }

    @PostMapping("/telegram/webhook")
    @Operation(summary = "Telegram Bot API webhook (verified with the secret token header)")
    public ResponseEntity<Void> telegramWebhook(
            @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secret,
            @RequestBody JsonNode update) {
        if (!telegram.configured() || secret == null || !MessageDigest.isEqual(
                secret.getBytes(StandardCharsets.UTF_8), telegram.webhookSecret().getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(403).build();
        }
        telegram.handleUpdate(update);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/notify-status")
    @Operation(summary = "Which alert channels are switched on (no secrets)")
    public Map<String, Object> status() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (ChannelStatusDto c : dispatcher.channelStatus()) {
            out.put(c.channel().toLowerCase(), c.ready());
        }
        out.put("telegramBot", telegram.username());
        out.put("telegramMode", telegram.mode());
        return out;
    }
}
