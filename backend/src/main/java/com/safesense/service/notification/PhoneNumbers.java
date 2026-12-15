package com.safesense.service.notification;

/** Phone number helpers: turns what people type ("98400 12345", "098400-12345") into E.164 ("+919840012345"). */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /**
     * Normalises a phone number to E.164, adding {@code defaultCountryCode} when the number has none.
     * Returns null for blank input and for anything that cannot be a phone number.
     */
    public static String toE164(String raw, String defaultCountryCode) {
        if (raw == null || raw.isBlank()) return null;
        String s = raw.trim();
        boolean plus = s.startsWith("+");
        String digits = s.replaceAll("\\D", "");
        if (digits.isEmpty()) return null;
        String cc = defaultCountryCode == null ? "" : defaultCountryCode.replaceAll("\\D", "");

        String e164;
        if (plus) {
            e164 = digits;
        } else if (digits.startsWith("00")) {
            e164 = digits.substring(2);
        } else if (!cc.isEmpty() && digits.startsWith("0") && digits.length() == 11) {
            e164 = cc + digits.substring(1);                 // trunk prefix, e.g. 098400 12345
        } else if (!cc.isEmpty() && digits.length() == 10) {
            e164 = cc + digits;                              // national number without country code
        } else if (!cc.isEmpty() && digits.startsWith(cc) && digits.length() == cc.length() + 10) {
            e164 = digits;                                   // country code typed without "+"
        } else {
            e164 = digits;
        }
        if (e164.length() < 8 || e164.length() > 15 || e164.startsWith("0")) return null;
        return "+" + e164;
    }

    /** Digits only, as WhatsApp's wa.me links expect (no "+"). */
    public static String waDigits(String e164) {
        return e164 == null ? null : e164.replaceAll("\\D", "");
    }
}
