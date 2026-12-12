package com.balajielectricals.store.dto;

import java.time.Instant;

public record BookingResponse(
        Long id,
        String bookingRef,
        String customerName,
        String customerPhone,
        String customerAddress,
        String serviceId,
        String serviceTitle,
        String preferredTime,
        String notes,
        String status,
        String whatsappStatus,
        Instant createdAt) {
}

