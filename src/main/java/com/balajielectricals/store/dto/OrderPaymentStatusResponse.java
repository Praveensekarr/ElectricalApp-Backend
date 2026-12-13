package com.balajielectricals.store.dto;

import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentMethod;
import com.balajielectricals.store.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record OrderPaymentStatusResponse(
        Long id,
        String orderRef,
        String invoiceNumber,
        LocalDate invoiceDate,
        OrderStatus status,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        Instant paidAt,
        BigDecimal paidAmount,
        String paidBy,
        String upiReference,
        Instant paymentReportedAt,
        String refundReference,
        String refundedBy,
        Instant refundedAt) {
}
