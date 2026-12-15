package com.safesense.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;
import java.util.List;

/** Typed view of the "app" section of application.yml. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        Cors cors,
        String uploadDir,
        String frontendUrl,
        String timezone,
        Osrm osrm,
        Demo demo,
        Route route,
        Sleep sleep,
        Alerts alerts,
        String publicUrl
) {
    public record Jwt(String secret, long expirationMinutes) { }

    public record Cors(List<String> allowedOrigins) { }

    public record Osrm(String url, boolean enabled, int timeoutMs) { }

    public record Demo(double centerLat, double centerLng, boolean seed) { }

    public record Route(double safetyWeight, double sampleSpacingM, double maxDistanceKm) { }

    public record Sleep(long watchdogMs) { }

    /** Guardian alert channels. A channel is switched on simply by setting its credentials. */
    public record Alerts(String defaultCountryCode, int hourlyLimitPerUser, int dailyLimit,
                         Email email, Telegram telegram, Twilio twilio) {
        public record Email(String brevoApiKey, String from, String fromName, String apiUrl) { }

        public record Telegram(String botToken, String mode, long pollMs, String apiBase) { }

        public record Twilio(String accountSid, String authToken, String smsFrom, String whatsappFrom, String apiBase) { }
    }

    /** Public https base URL of this deployment (Render sets RENDER_EXTERNAL_URL), or empty when local. */
    public String publicBase() {
        if (publicUrl == null || publicUrl.isBlank()) return "";
        String base = publicUrl.trim();
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    /** True when the app is reachable on a public https address (needed for Telegram webhooks). */
    public boolean hasPublicHttpsUrl() {
        String base = publicBase();
        return base.startsWith("https://") && !base.contains("localhost") && !base.contains("127.0.0.1");
    }

    public ZoneId zoneId() {
        try {
            return ZoneId.of(timezone == null || timezone.isBlank() ? "Asia/Kolkata" : timezone);
        } catch (Exception e) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    /** Frontend base URL without a trailing slash (used to build tracking links). */
    public String frontendBase() {
        String base = frontendUrl == null || frontendUrl.isBlank() ? "http://localhost:5173" : frontendUrl.trim();
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }
}
