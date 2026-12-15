package com.safesense.service.notification;

import com.safesense.model.Enums.NotificationType;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Renders an alert {@link NotificationService.Message} as plain text, Telegram HTML or an email. */
final class AlertText {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a, d MMM", Locale.ENGLISH);

    private AlertText() {
    }

    static String time(Instant at, ZoneId zone) {
        return TIME.withZone(zone).format(at == null ? Instant.now() : at);
    }

    static String mapsUrl(double lat, double lng) {
        return String.format(Locale.ROOT, "https://www.google.com/maps?q=%.6f,%.6f", lat, lng);
    }

    static String emoji(NotificationType type) {
        return switch (type) {
            case SOS_ALERT -> "🚨";
            case SOS_RESOLVED -> "✅";
            case LIVE_SHARE -> "📍";
            case JOURNEY -> "🌙";
            default -> "🛡️";
        };
    }

    /** Short text for SMS and WhatsApp (kept near two SMS segments). */
    static String plain(NotificationService.Message m, ZoneId zone) {
        StringBuilder sb = new StringBuilder();
        sb.append(m.urgent() ? "SOS: " : "SAFE SENSE: ").append(stripSosPrefix(m.title())).append(". ");
        if (m.body() != null && !m.body().isBlank()) sb.append(m.body().trim()).append(' ');
        String link = m.absoluteLink();
        if (link != null) {
            sb.append(m.urgent() ? "Live location: " : "Link: ").append(link).append(' ');
        } else if (m.hasLocation()) {
            sb.append("Location: ").append(mapsUrl(m.lat(), m.lng())).append(' ');
        }
        if (m.urgent() && m.senderPhone() != null) sb.append("Call: ").append(m.senderPhone()).append(' ');
        sb.append('(').append(time(m.at(), zone)).append(')');
        return sb.toString().trim();
    }

    /** Telegram message (parse_mode HTML). */
    static String telegramHtml(NotificationService.Message m, ZoneId zone) {
        StringBuilder sb = new StringBuilder();
        sb.append(emoji(m.type())).append(" <b>").append(esc(m.title())).append("</b>\n");
        if (m.body() != null && !m.body().isBlank()) sb.append(esc(m.body().trim())).append('\n');
        sb.append('\n').append("🕘 ").append(esc(time(m.at(), zone)));
        if (m.hasLocation()) {
            sb.append("\n📌 <a href=\"").append(esc(mapsUrl(m.lat(), m.lng()))).append("\">")
                    .append(String.format(Locale.ROOT, "%.5f, %.5f", m.lat(), m.lng())).append("</a>");
        }
        if (m.senderPhone() != null && (m.urgent() || m.type() == NotificationType.JOURNEY)) {
            sb.append("\n📞 ").append(esc(m.senderPhone()));
        }
        String link = m.absoluteLink();
        if (link != null && !publicHttps(link)) {
            // Telegram buttons need a public https address, so local links go in the text instead
            sb.append("\n🔗 ").append(esc(link));
        }
        return sb.toString();
    }

    static boolean publicHttps(String url) {
        return url != null && url.startsWith("https://") && !url.contains("localhost") && !url.contains("127.0.0.1");
    }

    /** Email subject. */
    static String subject(NotificationService.Message m) {
        return emoji(m.type()) + " " + m.title();
    }

    /** Email HTML body (inline styles, table layout, so it renders in Gmail and Outlook). */
    static String emailHtml(NotificationService.Message m, ZoneId zone) {
        String accent = switch (m.type()) {
            case SOS_ALERT -> "#b91c1c";
            case SOS_RESOLVED -> "#15803d";
            default -> "#0f766e";
        };
        String link = m.absoluteLink();
        StringBuilder rows = new StringBuilder();
        rows.append(row("Time", esc(time(m.at(), zone))));
        if (m.hasLocation()) {
            String maps = mapsUrl(m.lat(), m.lng());
            rows.append(row("Last location", "<a href=\"" + esc(maps) + "\" style=\"color:#0f766e\">"
                    + String.format(Locale.ROOT, "%.5f, %.5f", m.lat(), m.lng()) + " (open map)</a>"));
        }
        if (m.senderPhone() != null && (m.urgent() || m.type() == NotificationType.JOURNEY)) {
            String tel = m.senderPhone().replaceAll("[^+0-9]", "");
            rows.append(row("Phone", "<a href=\"tel:" + esc(tel) + "\" style=\"color:#0f766e\">" + esc(m.senderPhone()) + "</a>"));
        }
        String button = link == null ? "" :
                "<tr><td style=\"padding:8px 24px 4px\"><a href=\"" + esc(link) + "\" style=\"display:inline-block;background:"
                        + accent + ";color:#ffffff;text-decoration:none;font-weight:600;padding:12px 20px;border-radius:10px\">"
                        + (m.urgent() || m.type() == NotificationType.LIVE_SHARE || m.type() == NotificationType.JOURNEY
                        ? "Open live location" : "Open SAFE SENSE") + "</a></td></tr>";
        String who = m.senderName() == null ? "a SAFE SENSE user" : esc(m.senderName());
        return "<!doctype html><html><body style=\"margin:0;background:#f1f5f9;font-family:Segoe UI,Roboto,Helvetica,Arial,sans-serif;color:#0f172a\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"padding:24px 12px\"><tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:560px;background:#ffffff;border-radius:14px;overflow:hidden\">"
                + "<tr><td style=\"background:" + accent + ";color:#ffffff;padding:18px 24px;font-size:20px;font-weight:700\">"
                + emoji(m.type()) + " " + esc(m.title()) + "</td></tr>"
                + (m.body() == null || m.body().isBlank() ? "" :
                "<tr><td style=\"padding:20px 24px 8px;font-size:16px;line-height:1.5\">" + esc(m.body().trim()) + "</td></tr>")
                + "<tr><td style=\"padding:8px 24px\"><table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" style=\"font-size:14px;line-height:1.6\">"
                + rows + "</table></td></tr>"
                + button
                + (m.urgent() ? "<tr><td style=\"padding:12px 24px 0;font-size:14px;color:#b91c1c\"><b>If you think they are in danger, call 112.</b></td></tr>" : "")
                + "<tr><td style=\"padding:20px 24px;font-size:12px;color:#64748b;line-height:1.5\">You are getting this because "
                + who + " added you to their Guardian Circle in SAFE SENSE. If you don't know them, you can ignore this email.</td></tr>"
                + "</table></td></tr></table></body></html>";
    }

    private static String row(String label, String valueHtml) {
        return "<tr><td style=\"color:#64748b;padding:2px 16px 2px 0;vertical-align:top\">" + label + "</td><td>" + valueHtml + "</td></tr>";
    }

    private static String stripSosPrefix(String title) {
        return title != null && title.startsWith("SOS: ") ? title.substring(5) : String.valueOf(title);
    }

    static String esc(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
