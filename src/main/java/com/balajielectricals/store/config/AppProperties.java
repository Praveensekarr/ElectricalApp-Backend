package com.balajielectricals.store.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/** Technical settings bound from {@code app.*}. */
@ConfigurationProperties(prefix = "app")
@Validated
public record AppProperties(
        @NotNull @Valid Jwt jwt,
        @DefaultValue @Valid Cors cors,
        @DefaultValue Admin admin,
        @DefaultValue @Valid RateLimit rateLimit,
        @DefaultValue @Valid WhatsApp whatsapp,
        @DefaultValue @Valid Orders orders,
        @DefaultValue("http://localhost:5173") String frontendBaseUrl) {

    public record Jwt(
            @NotBlank @Size(min = 32, message = "app.jwt.secret (JWT_SECRET) must be at least 32 characters") String secret,
            @NotBlank @DefaultValue("balaji-electricals-api") String issuer,
            @Min(5) @Max(10080) @DefaultValue("480") long expirationMinutes) {
    }

    public record Cors(@DefaultValue("http://localhost:5173") List<String> allowedOrigins) {
    }

    public record Admin(String username, String password) {
    }

    public record RateLimit(
            @Min(1) @DefaultValue("10") int loginPerMinute,
            @Min(1) @DefaultValue("12") int ordersPerMinute) {
    }

    public record WhatsApp(
            @DefaultValue("mock") String provider,
            @DefaultValue("") String token,
            @DefaultValue("") String phoneNumberId,
            @DefaultValue("v20.0") String apiVersion,
            @DefaultValue("919442190934") String storeAlertPhone,
            @DefaultValue("true") boolean enabled) {
    }

    public record Orders(
            @Min(1) @DefaultValue("30") int unpaidExpiryMinutes,
            @Min(1) @DefaultValue("1440") int unpaidExpiryMinutesCash) {
    }
}
