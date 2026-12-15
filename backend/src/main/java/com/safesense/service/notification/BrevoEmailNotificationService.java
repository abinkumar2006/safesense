package com.safesense.service.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.safesense.config.AppProperties;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Email alerts through Brevo's transactional email API (HTTPS, so it also works on hosts that block SMTP,
 * such as Render's free plan). Needs BREVO_API_KEY and MAIL_FROM, a sender address verified in Brevo.
 */
@Service
public class BrevoEmailNotificationService implements NotificationService {

    private static final String API = "https://api.brevo.com/v3/smtp/email";
    /** Reserved example domains (RFC 2606/6761) never receive real mail. */
    private static final Set<String> PLACEHOLDER_TLDS = Set.of("test", "example", "invalid", "localhost");

    private final AppProperties props;
    private final ObjectMapper json;

    public BrevoEmailNotificationService(AppProperties props, ObjectMapper json) {
        this.props = props;
        this.json = json;
    }

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public String provider() {
        return "Brevo";
    }

    @Override
    public boolean configured() {
        AppProperties.Alerts.Email e = settings();
        return e != null && notBlank(e.brevoApiKey()) && notBlank(e.from());
    }

    @Override
    public boolean supports(Target target) {
        return target != null && notBlank(target.email()) && !placeholder(target.email());
    }

    @Override
    public Result send(Target target, Message message) {
        AppProperties.Alerts.Email e = settings();
        ObjectNode body = json.createObjectNode();
        ObjectNode sender = body.putObject("sender");
        sender.put("email", e.from().trim());
        sender.put("name", notBlank(e.fromName()) ? e.fromName().trim() : "SAFE SENSE Alerts");
        ObjectNode to = body.putArray("to").addObject();
        to.put("email", target.email().trim());
        if (notBlank(target.name())) to.put("name", target.name());
        body.put("subject", AlertText.subject(message));
        body.put("htmlContent", AlertText.emailHtml(message, props.zoneId()));
        body.put("textContent", AlertText.plain(message, props.zoneId()));
        body.putArray("tags").add("safesense").add(message.type().name().toLowerCase(Locale.ROOT));

        String url = e.apiUrl() == null || e.apiUrl().isBlank() ? API : e.apiUrl().trim();
        Http.Response r = Http.postJson(url, Map.of("api-key", e.brevoApiKey().trim()), body.toString(), Http.DEFAULT_TIMEOUT);
        if (r.ok()) return Result.sent(channel(), "Emailed " + target.email());
        return Result.failed(channel(), "Email not sent: " + reason(r));
    }

    private String reason(Http.Response r) {
        String msg = null;
        try {
            JsonNode n = json.readTree(r.body());
            if (n.hasNonNull("message")) msg = n.get("message").asText();
        } catch (Exception ignored) {
            // not JSON
        }
        if (r.status() == 401) return "the Brevo API key was rejected (check BREVO_API_KEY)";
        if (msg != null && msg.toLowerCase(Locale.ROOT).contains("sender")) {
            return "the sender address is not verified in Brevo (check MAIL_FROM)";
        }
        return msg != null ? msg : "Brevo answered HTTP " + r.status();
    }

    static boolean placeholder(String email) {
        String e = email.trim().toLowerCase(Locale.ROOT);
        int at = e.lastIndexOf('@');
        if (at < 0) return true;
        String domain = e.substring(at + 1);
        if (domain.equals("example.com") || domain.equals("example.org") || domain.equals("example.net")) return true;
        int dot = domain.lastIndexOf('.');
        return PLACEHOLDER_TLDS.contains(dot < 0 ? domain : domain.substring(dot + 1));
    }

    private AppProperties.Alerts.Email settings() {
        return props.alerts() == null ? null : props.alerts().email();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
