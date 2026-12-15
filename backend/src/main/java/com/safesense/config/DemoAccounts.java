package com.safesense.config;

import com.safesense.model.User;

import java.util.Locale;
import java.util.Set;

/**
 * The shared demo logins created by {@link DataSeeder}. Anyone can sign in to them, so alerts raised from
 * these accounts stay inside the app: no email, Telegram, SMS or WhatsApp message is sent to real people.
 */
public final class DemoAccounts {

    private static final Set<String> EMAILS = Set.of(
            DataSeeder.CITIZEN_EMAIL, DataSeeder.GUARDIAN_EMAIL, DataSeeder.ADMIN_EMAIL);

    private DemoAccounts() {
    }

    public static boolean isDemo(User user) {
        return user != null && user.getEmail() != null && EMAILS.contains(user.getEmail().toLowerCase(Locale.ROOT));
    }
}
