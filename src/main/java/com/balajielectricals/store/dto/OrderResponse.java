package com.balajielectricals.store.dto;

import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** An order together with everything printed on its GST tax invoice. */
public record OrderResponse(
        Long id,
        String invoiceNumber,
        LocalDate invoiceDate,
        OrderStatus status,
        PaymentStatus paymentStatus,
        Instant paidAt,
        Seller seller,
        Buyer buyer,
        String fulfillment,
        PricingResponse pricing,
        Instant createdAt,
        boolean whatsappOptIn,
        String whatsappPhone,
        String estimatedDeliveryTime,
        String whatsappStatus) {

    public record Seller(String name, String address, List<String> phones, String gstin) {
    }

    public record Buyer(String name, String phone, String address, String gstin) {
    }
}
