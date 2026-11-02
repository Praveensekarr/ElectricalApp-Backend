package com.balajielectricals.store.config;

import com.balajielectricals.store.util.Gstin;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Seller details printed on invoices, plus tax / delivery / coupon settings. Bound from {@code store.*}. */
@ConfigurationProperties(prefix = "store")
@Validated
public record StoreProperties(
        @NotBlank String name,
        @NotBlank String address,
        @NotBlank String gstin,
        @NotEmpty List<String> phones,
        @NotBlank @DefaultValue("BE") String invoicePrefix,
        @NotNull @DecimalMin("0") @DecimalMax("100") @DefaultValue("18") BigDecimal gstRate,
        @NotNull @DecimalMin("0") @DefaultValue("10000") BigDecimal freeDeliveryThreshold,
        String defaultFulfillment,
        Map<String, @Valid Coupon> coupons) {

    public record Coupon(
            @NotNull @DecimalMin("0.01") @DecimalMax("100") BigDecimal percent,
            @NotNull @DecimalMin("0") BigDecimal minOrder) {
    }

    public StoreProperties {
        if (!Gstin.isValid(gstin)) {
            throw new IllegalArgumentException("store.gstin is not a valid GSTIN: " + gstin);
        }
        // Coupon codes are matched case-insensitively; keys from env vars arrive lower-cased.
        Map<String, Coupon> normalised = new LinkedHashMap<>();
        if (coupons != null) {
            coupons.forEach((code, coupon) -> normalised.put(code.trim().toUpperCase(Locale.ROOT), coupon));
        }
        coupons = Map.copyOf(normalised);
    }

    /** "33" for a Tamil Nadu GSTIN. Sales to a buyer with a different state code are inter-state (IGST). */
    public String stateCode() {
        return Gstin.stateCode(gstin);
    }
}
