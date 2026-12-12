package com.balajielectricals.store.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookingRequest(
        @NotBlank @Size(max = 120) String customerName,
        @NotBlank @Size(min = 10, max = 15) String customerPhone,
        @NotBlank @Size(max = 500) String customerAddress,
        @NotBlank @Size(max = 50) String serviceId,
        @NotBlank @Size(max = 200) String serviceTitle,
        @NotBlank @Size(max = 100) String preferredTime,
        @Size(max = 1000) String notes) {
}

