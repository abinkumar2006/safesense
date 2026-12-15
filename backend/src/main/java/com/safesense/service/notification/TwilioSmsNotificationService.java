package com.safesense.service.notification;

import com.safesense.config.AppProperties;
import org.springframework.stereotype.Service;

/** SMS alerts through Twilio. Needs TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN and TWILIO_SMS_FROM. */
@Service
public class TwilioSmsNotificationService implements NotificationService {

    private final TwilioClient twilio;
    private final AppProperties props;

    public TwilioSmsNotificationService(TwilioClient twilio, AppProperties props) {
        this.twilio = twilio;
        this.props = props;
    }

    @Override
    public String channel() {
        return "SMS";
    }

    @Override
    public String provider() {
        return "Twilio";
    }

    @Override
    public boolean configured() {
        return twilio.hasAccount() && twilio.smsFrom() != null;
    }

    @Override
    public boolean supports(Target target) {
        return target != null && e164(target) != null;
    }

    @Override
    public Result send(Target target, Message message) {
        String to = e164(target);
        String error = twilio.send(twilio.smsFrom(), to, AlertText.plain(message, props.zoneId()));
        return error == null ? Result.sent(channel(), "Text message to " + to) : Result.failed(channel(), "SMS not sent: " + error);
    }

    private String e164(Target target) {
        return PhoneNumbers.toE164(target.phone(), props.notify() == null ? "91" : props.notify().defaultCountryCode());
    }
}
