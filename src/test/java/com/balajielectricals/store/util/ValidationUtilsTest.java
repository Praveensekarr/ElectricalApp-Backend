package com.balajielectricals.store.util;

import com.balajielectricals.store.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidationUtilsTest {

    @Test
    void phoneNumbersAreNormalisedToTenDigits() {
        assertEquals("9442190934", PhoneNumbers.normalizeIndianMobile("94421 90934"));
        assertEquals("9442190934", PhoneNumbers.normalizeIndianMobile("+91 94421-90934"));
        assertEquals("9789776313", PhoneNumbers.normalizeIndianMobile("09789776313"));
    }

    @Test
    void badPhoneNumbersAreRejected() {
        assertThrows(BusinessRuleException.class, () -> PhoneNumbers.normalizeIndianMobile("12345"));
        assertThrows(BusinessRuleException.class, () -> PhoneNumbers.normalizeIndianMobile("5442190934")); // starts with 5
        assertThrows(BusinessRuleException.class, () -> PhoneNumbers.normalizeIndianMobile(null));
    }

    @Test
    void storesOwnGstinPassesFormatAndChecksum() {
        assertTrue(Gstin.isValid("33BIBPR8021G1ZH"));
        assertEquals("33", Gstin.stateCode("33BIBPR8021G1ZH"));
    }

    @Test
    void gstinTyposAreCaught() {
        assertFalse(Gstin.isValid("33BIBPR8021G1ZX"));   // wrong check character
        assertFalse(Gstin.isValid("33BIBPR8021G1Z"));    // too short
        assertFalse(Gstin.isValid("33BIBPR8021G1AH"));   // 14th char must be Z
    }

    @Test
    void gstinNormalisationUppercasesAndTreatsBlankAsAbsent() {
        assertEquals("33BIBPR8021G1ZH", Gstin.normalizeOrNull("  33bibpr8021g1zh "));
        assertNull(Gstin.normalizeOrNull(""));
        assertNull(Gstin.normalizeOrNull("   "));
        assertNull(Gstin.normalizeOrNull(null));
        assertThrows(BusinessRuleException.class, () -> Gstin.normalizeOrNull("not-a-gstin"));
    }
}
