package com.balajielectricals.store.dto;

import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentMethod;
import com.balajielectricals.store.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record OrderSummaryResponse(
        Long id, String orderRef, String invoiceNumber, LocalDate invoiceDate,
        OrderStatus status, PaymentMethod paymentMethod, PaymentStatus paymentStatus,
        String buyerName, String buyerPhone, BigDecimal grandTotal, Instant createdAt,
        String estimatedDeliveryTime, String whatsappStatus, String upiReference, Instant paymentReportedAt,
        BigDecimal paidAmount, String paidBy, Instant paidAt,
        String refundReference, String refundedBy, Instant refundedAt) {
}
