package com.balajielectricals.store.dto;

import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentMethod;
import com.balajielectricals.store.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** An order together with everything printed on its GST tax invoice. */
public record OrderResponse(
        Long id,
        String orderRef,
        String publicToken,
        String invoiceNumber,
        LocalDate invoiceDate,
        OrderStatus status,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        Instant paidAt,
        BigDecimal paidAmount,
        String paidBy,
        Seller seller,
        Buyer buyer,
        String fulfillment,
        PricingResponse pricing,
        Instant createdAt,
        boolean whatsappOptIn,
        String whatsappPhone,
        String estimatedDeliveryTime,
        String whatsappStatus,
        String upiReference,
        Instant paymentReportedAt,
        String refundReference,
        String refundedBy,
        Instant refundedAt) {

    public record Seller(String name, String address, List<String> phones, String gstin) {
    }

    public record Buyer(String name, String phone, String address, String gstin) {
    }
}
