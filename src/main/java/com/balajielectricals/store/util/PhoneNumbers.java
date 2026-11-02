package com.balajielectricals.store.util;

import com.balajielectricals.store.exception.BusinessRuleException;

public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /**
     * Normalises "+91 94421 90934", "094421-90934", "9442190934" to the 10-digit form "9442190934".
     * Indian mobile numbers start with 6-9.
     */
    public static String normalizeIndianMobile(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("\\D", "");
        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        } else if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        if (!digits.matches("[6-9][0-9]{9}")) {
            throw new BusinessRuleException("INVALID_PHONE", "Enter a valid 10-digit Indian mobile number");
        }
        return digits;
    }
}
