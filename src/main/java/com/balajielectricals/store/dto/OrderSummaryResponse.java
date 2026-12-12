package com.balajielectricals.store.dto;

import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record OrderSummaryResponse(
        Long id, String invoiceNumber, LocalDate invoiceDate,
        OrderStatus status, PaymentStatus paymentStatus,
        String buyerName, String buyerPhone, BigDecimal grandTotal, Instant createdAt,
        String estimatedDeliveryTime, String whatsappStatus) {
}
