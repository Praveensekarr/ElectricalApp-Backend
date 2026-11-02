package com.balajielectricals.store.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Create / update payload for the admin console.
 * {@code stock} is used only when creating; later stock changes go through the dedicated stock endpoint so a
 * product edit can never overwrite units sold in the meantime.
 */
public record ProductRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 100) String brand,
        @NotBlank @Size(max = 100) String category,
        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal price,
        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal mrp,
        @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal bulkPrice,
        @Min(2) @Max(100000) Integer bulkMinQty,
        @Min(0) @Max(1000000) Integer stock,
        @DecimalMin("0.0") @DecimalMax("5.0") @Digits(integer = 1, fraction = 1) BigDecimal rating,
        @Min(0) @Max(10000000) Integer reviews,
        @Size(max = 80) String badge,
        @Size(max = 80) String isiCode,
        @Size(max = 120) String voltageGrade,
        @Size(max = 200) String warranty,
        @Size(max = 1000) String specs,
        @Size(max = 2000) String description,
        @Size(max = 1000) String application,
        @Size(max = 1000) @Pattern(regexp = "^(https?://|/)\\S+$", message = "must be an http(s) URL or a /path") String image,
        Boolean active) {
}
