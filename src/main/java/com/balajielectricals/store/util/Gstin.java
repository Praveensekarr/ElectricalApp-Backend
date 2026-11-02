package com.balajielectricals.store.util;

import com.balajielectricals.store.exception.BusinessRuleException;

import java.util.Locale;
import java.util.regex.Pattern;

/** GSTIN parsing and validation (format + the mod-36 check character). */
public final class Gstin {

    private static final String CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final Pattern FORMAT =
            Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");

    private Gstin() {
    }

    /** Returns the upper-cased GSTIN, or null when the input is blank. Throws if non-blank and invalid. */
    public static String normalizeOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!isValid(value)) {
            throw new BusinessRuleException("INVALID_GSTIN", "Enter a valid 15-character GSTIN");
        }
        return value;
    }

    public static boolean isValid(String gstin) {
        return gstin != null
                && FORMAT.matcher(gstin).matches()
                && gstin.charAt(14) == checkCharacter(gstin.substring(0, 14));
    }

    /** First two digits of a GSTIN identify the state (33 = Tamil Nadu). */
    public static String stateCode(String gstin) {
        return gstin.substring(0, 2);
    }

    static char checkCharacter(String first14) {
        int sum = 0;
        for (int i = 0; i < first14.length(); i++) {
            int value = CHARS.indexOf(first14.charAt(i));
            int product = value * (i % 2 == 0 ? 1 : 2);
            sum += product / 36 + product % 36;
        }
        return CHARS.charAt((36 - (sum % 36)) % 36);
    }
}
