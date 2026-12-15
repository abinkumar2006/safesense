package com.safesense.service.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.safesense.config.AppProperties;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/** Sends SMS and WhatsApp messages through Twilio's Messages API (optional channel). */
@Component
public class TwilioClient {

    private final AppProperties props;
    private final ObjectMapper json;

    public TwilioClient(AppProperties props, ObjectMapper json) {
        this.props = props;
        this.json = json;
    }

    boolean hasAccount() {
        AppProperties.Alerts.Twilio t = settings();
        return t != null && notBlank(t.accountSid()) && notBlank(t.authToken());
    }

    String smsFrom() {
        AppProperties.Alerts.Twilio t = settings();
        return t == null ? null : blankToNull(t.smsFrom());
    }

    String whatsappFrom() {
        AppProperties.Alerts.Twilio t = settings();
        return t == null ? null : blankToNull(t.whatsappFrom());
    }

    /** Returns null when Twilio accepted the message, otherwise a short reason. */
    String send(String from, String to, String body) {
        AppProperties.Alerts.Twilio t = settings();
        String base = t.apiBase() == null || t.apiBase().isBlank() ? "https://api.twilio.com" : t.apiBase().trim();
        String url = base + "/2010-04-01/Accounts/" + Http.encode(t.accountSid().trim()) + "/Messages.json";
        String auth = Base64.getEncoder().encodeToString(
                (t.accountSid().trim() + ":" + t.authToken().trim()).getBytes(StandardCharsets.UTF_8));
        Map<String, String> form = new LinkedHashMap<>();
        form.put("To", to);
        form.put("From", from);
        form.put("Body", body);
        Http.Response r = Http.postForm(url, Map.of("Authorization", "Basic " + auth), form, Http.DEFAULT_TIMEOUT);
        if (r.ok()) return null;
        try {
            JsonNode n = json.readTree(r.body());
            if (n.hasNonNull("message")) return n.get("message").asText();
        } catch (Exception ignored) {
            // not JSON
        }
        return r.status() == 401 ? "Twilio rejected the account SID or auth token" : "Twilio answered HTTP " + r.status();
    }

    private AppProperties.Alerts.Twilio settings() {
        return props.alerts() == null ? null : props.alerts().twilio();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String blankToNull(String s) {
        return notBlank(s) ? s.trim() : null;
    }
}
