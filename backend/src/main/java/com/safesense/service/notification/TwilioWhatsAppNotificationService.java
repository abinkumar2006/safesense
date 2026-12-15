package com.safesense.service.notification;

import com.safesense.config.AppProperties;
import org.springframework.stereotype.Service;

/**
 * WhatsApp alerts through Twilio. Needs TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN and TWILIO_WHATSAPP_FROM
 * (for the Twilio sandbox, +14155238886; each guardian first sends the sandbox "join" code to it).
 */
@Service
public class TwilioWhatsAppNotificationService implements NotificationService {

    private final TwilioClient twilio;
    private final AppProperties props;

    public TwilioWhatsAppNotificationService(TwilioClient twilio, AppProperties props) {
        this.twilio = twilio;
        this.props = props;
    }

    @Override
    public String channel() {
        return "WHATSAPP";
    }

    @Override
    public String provider() {
        return "Twilio";
    }

    @Override
    public boolean configured() {
        return twilio.hasAccount() && twilio.whatsappFrom() != null;
    }

    @Override
    public boolean supports(Target target) {
        return target != null && e164(target) != null;
    }

    @Override
    public Result send(Target target, Message message) {
        String to = e164(target);
        String from = twilio.whatsappFrom();
        String error = twilio.send(from.startsWith("whatsapp:") ? from : "whatsapp:" + from, "whatsapp:" + to,
                AlertText.plain(message, props.zoneId()));
        return error == null ? Result.sent(channel(), "WhatsApp message to " + to)
                : Result.failed(channel(), "WhatsApp not sent: " + error);
    }

    private String e164(Target target) {
        return PhoneNumbers.toE164(target.phone(), props.alerts() == null ? "91" : props.alerts().defaultCountryCode());
    }
}
