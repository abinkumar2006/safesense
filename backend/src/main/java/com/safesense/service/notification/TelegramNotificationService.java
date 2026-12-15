package com.safesense.service.notification;

import com.safesense.config.AppProperties;
import com.safesense.model.Enums.NotificationType;
import org.springframework.stereotype.Service;

/** Telegram alerts to guardians who connected through their invite link. Free, instant, works worldwide. */
@Service
public class TelegramNotificationService implements NotificationService {

    private final TelegramBot bot;
    private final AppProperties props;

    public TelegramNotificationService(TelegramBot bot, AppProperties props) {
        this.bot = bot;
        this.props = props;
    }

    @Override
    public String channel() {
        return "TELEGRAM";
    }

    @Override
    public String provider() {
        return bot.username() != null ? "@" + bot.username() : "Telegram";
    }

    @Override
    public boolean configured() {
        return bot.configured();
    }

    @Override
    public boolean supports(Target target) {
        return target != null && target.telegramChatId() != null;
    }

    @Override
    public Result send(Target target, Message message) {
        try {
            String button = switch (message.type()) {
                case SOS_ALERT, LIVE_SHARE, JOURNEY -> "📍 Open live location";
                default -> "Open SAFE SENSE";
            };
            bot.sendMessage(target.telegramChatId(), AlertText.telegramHtml(message, props.zoneId()), button, message.absoluteLink());
            if (message.type() == NotificationType.SOS_ALERT && message.hasLocation()) {
                bot.sendLocation(target.telegramChatId(), message.lat(), message.lng());
            }
            return Result.sent(channel(), "Telegram message delivered");
        } catch (IllegalStateException e) {
            String reason = e.getMessage() != null && e.getMessage().contains("blocked")
                    ? "they blocked the bot - send them a new invite" : e.getMessage();
            return Result.failed(channel(), "Telegram not sent: " + reason);
        }
    }
}
