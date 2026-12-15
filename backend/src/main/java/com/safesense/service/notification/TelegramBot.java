package com.safesense.service.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.safesense.config.AppProperties;
import com.safesense.model.GuardianContact;
import com.safesense.repository.GuardianContactRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * The SAFE SENSE Telegram bot (TELEGRAM_BOT_TOKEN from @BotFather).
 *
 * <p>Guardians join by opening their personal invite link, t.me/&lt;bot&gt;?start=&lt;code&gt;, and pressing
 * Start: the bot receives "/start &lt;code&gt;" and links that Telegram chat to the guardian entry. Updates
 * arrive by webhook when the app has a public https URL (Render), otherwise by polling (local runs).
 */
@Component
public class TelegramBot {

    private static final Logger log = LoggerFactory.getLogger(TelegramBot.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final AppProperties props;
    private final ObjectMapper json;
    private final GuardianContactRepository guardians;
    private final TransactionTemplate tx;

    private volatile String username;
    private volatile String mode = "off";
    private volatile String lastError;
    private volatile Instant lastAttempt = Instant.EPOCH;
    private long offset;

    public TelegramBot(AppProperties props, ObjectMapper json, GuardianContactRepository guardians,
                       PlatformTransactionManager txManager) {
        this.props = props;
        this.json = json;
        this.guardians = guardians;
        this.tx = new TransactionTemplate(txManager);
    }

    public boolean configured() {
        return token() != null && !"off".equalsIgnoreCase(settingMode());
    }

    /** True once the token was checked with Telegram (getMe). */
    public boolean ready() {
        return username != null;
    }

    public String username() {
        return username;
    }

    public String mode() {
        return mode;
    }

    public String lastError() {
        return lastError;
    }

    /** Invite link a guardian opens to connect, or null when the bot is not ready. */
    public String inviteUrl(String code) {
        return username == null || code == null ? null : "https://t.me/" + username + "?start=" + code;
    }

    // ------------------------------------------------------------------ startup

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!configured()) return;
        lastAttempt = Instant.now();
        try {
            connect();
        } catch (RuntimeException e) {
            lastError = e.getMessage();
            log.warn("Telegram bot not started: {}", e.getMessage());
        }
    }

    /** Checks the token and sets up webhook or polling. Safe to call again (e.g. after a failure). */
    synchronized void connect() {
        JsonNode me = call("getMe", json.createObjectNode());
        username = me.path("username").asText(null);
        boolean webhook = switch (settingMode().toLowerCase()) {
            case "webhook" -> true;
            case "polling" -> false;
            default -> props.hasPublicHttpsUrl();
        };
        if (webhook) {
            ObjectNode body = json.createObjectNode();
            body.put("url", props.publicBase() + "/api/public/telegram/webhook");
            body.put("secret_token", webhookSecret());
            body.putArray("allowed_updates").add("message");
            body.put("max_connections", 10);
            call("setWebhook", body);
            mode = "webhook";
        } else {
            call("deleteWebhook", json.createObjectNode());
            mode = "polling";
        }
        lastError = null;
        log.info("Telegram bot @{} connected ({})", username, mode);
    }

    /** Secret Telegram sends back in X-Telegram-Bot-Api-Secret-Token, derived from the bot token. */
    public String webhookSecret() {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(("safesense-webhook:" + token()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d).substring(0, 48);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ receiving updates

    @Scheduled(fixedDelayString = "${app.alerts.telegram.poll-ms:3000}", initialDelay = 8000)
    public void poll() {
        if (!"polling".equals(mode)) {
            // retry a failed start every few minutes
            if (configured() && username == null && lastAttempt.plus(Duration.ofMinutes(3)).isBefore(Instant.now())) start();
            return;
        }
        try {
            ObjectNode body = json.createObjectNode();
            body.put("offset", offset);
            body.put("timeout", 0);
            body.putArray("allowed_updates").add("message");
            JsonNode updates = call("getUpdates", body);
            for (JsonNode u : updates) {
                offset = Math.max(offset, u.path("update_id").asLong() + 1);
                handleUpdate(u);
            }
        } catch (RuntimeException e) {
            log.debug("Telegram polling failed: {}", e.getMessage());
        }
    }

    /** Handles one update (from the webhook or polling). */
    public void handleUpdate(JsonNode update) {
        JsonNode msg = update.path("message");
        if (msg.isMissingNode() || !msg.path("chat").has("id")) return;
        long chatId = msg.path("chat").path("id").asLong();
        String text = msg.path("text").asText("").trim();
        String firstName = msg.path("from").path("first_name").asText("there");
        try {
            if (text.startsWith("/start")) {
                String code = text.length() > 6 ? text.substring(6).trim() : "";
                reply(chatId, code.isEmpty() ? help(firstName) : link(code, chatId));
            } else if (text.startsWith("/stop")) {
                reply(chatId, unlink(chatId));
            } else if (text.startsWith("/status")) {
                reply(chatId, status(chatId));
            } else {
                reply(chatId, help(firstName));
            }
        } catch (RuntimeException e) {
            log.warn("Telegram update from chat {} failed: {}", chatId, e.getMessage());
        }
    }

    private String link(String code, long chatId) {
        if (!code.matches("[A-Za-z0-9_-]{8,64}")) return invalidCode();
        String owner = tx.execute(s -> guardians.findByTelegramLinkCode(code).map(g -> {
            g.setTelegramChatId(chatId);
            g.setTelegramLinkedAt(Instant.now());
            return g.getOwner().getFullName();
        }).orElse(null));
        if (owner == null) return invalidCode();
        return "✅ <b>You're connected.</b>\nYou are now in <b>" + AlertText.esc(owner) + "</b>'s Guardian Circle on SAFE SENSE. "
                + "If they raise an SOS you'll get an alert here straight away, with their live location.\n\n"
                + "Send /stop at any time to stop these alerts.";
    }

    private String unlink(long chatId) {
        Integer n = tx.execute(s -> {
            List<GuardianContact> list = guardians.findByTelegramChatId(chatId);
            list.forEach(g -> {
                g.setTelegramChatId(null);
                g.setTelegramLinkedAt(null);
            });
            return list.size();
        });
        return n == null || n == 0 ? "You weren't receiving any SAFE SENSE alerts here."
                : "🔕 Done. You will no longer get SAFE SENSE alerts in this chat.";
    }

    private String status(long chatId) {
        List<String> owners = tx.execute(s -> guardians.findByTelegramChatId(chatId).stream()
                .map(g -> g.getOwner().getFullName()).distinct().toList());
        if (owners == null || owners.isEmpty()) return "You aren't anyone's guardian here yet. Open the invite link they sent you.";
        return "🛡️ You get SAFE SENSE alerts here for: <b>" + AlertText.esc(String.join(", ", owners)) + "</b>.";
    }

    private static String invalidCode() {
        return "This invite link isn't valid any more. Ask them to send you a new one from SAFE SENSE (Guardian Circle → Connect Telegram).";
    }

    private static String help(String firstName) {
        return "👋 Hi " + AlertText.esc(firstName) + "! This is the SAFE SENSE alert bot.\n"
                + "To get someone's SOS alerts, open the invite link they sent you from SAFE SENSE and press <b>Start</b>.\n"
                + "/status shows whose alerts you get, /stop turns them off.";
    }

    // ------------------------------------------------------------------ sending

    /** Sends an HTML message, with an optional link button (Telegram accepts only public https URLs there). */
    public void sendMessage(long chatId, String html, String buttonText, String buttonUrl) {
        ObjectNode body = json.createObjectNode();
        body.put("chat_id", chatId);
        body.put("text", html);
        body.put("parse_mode", "HTML");
        body.put("disable_web_page_preview", true);
        if (buttonText != null && AlertText.publicHttps(buttonUrl)) {
            ArrayNode row = body.putObject("reply_markup").putArray("inline_keyboard").addArray();
            row.addObject().put("text", buttonText).put("url", buttonUrl);
        }
        call("sendMessage", body);
    }

    public void sendLocation(long chatId, double lat, double lng) {
        ObjectNode body = json.createObjectNode();
        body.put("chat_id", chatId);
        body.put("latitude", lat);
        body.put("longitude", lng);
        call("sendLocation", body);
    }

    private void reply(long chatId, String html) {
        sendMessage(chatId, html, null, null);
    }

    /** Calls a Bot API method and returns its "result", or throws with Telegram's description. */
    JsonNode call(String method, ObjectNode body) {
        String token = token();
        if (token == null) throw new IllegalStateException("TELEGRAM_BOT_TOKEN is not set");
        AppProperties.Alerts.Telegram t = props.alerts().telegram();
        String base = t.apiBase() == null || t.apiBase().isBlank() ? "https://api.telegram.org" : t.apiBase().trim();
        Http.Response r = Http.postJson(base + "/bot" + token + "/" + method, Map.of(), body.toString(), TIMEOUT);
        JsonNode n;
        try {
            n = json.readTree(r.body());
        } catch (Exception e) {
            throw new IllegalStateException("Telegram answered HTTP " + r.status());
        }
        if (!n.path("ok").asBoolean(false)) {
            String d = n.path("description").asText("HTTP " + r.status());
            if (r.status() == 401 || r.status() == 404) d = "the bot token was rejected (check TELEGRAM_BOT_TOKEN)";
            throw new IllegalStateException(d);
        }
        return n.path("result");
    }

    private String token() {
        AppProperties.Alerts.Telegram t = props.alerts() == null ? null : props.alerts().telegram();
        return t == null || t.botToken() == null || t.botToken().isBlank() ? null : t.botToken().trim();
    }

    private String settingMode() {
        AppProperties.Alerts.Telegram t = props.alerts() == null ? null : props.alerts().telegram();
        return t == null || t.mode() == null || t.mode().isBlank() ? "auto" : t.mode().trim();
    }
}
