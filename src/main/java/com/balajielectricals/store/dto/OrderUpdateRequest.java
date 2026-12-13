package com.balajielectricals.store.dto;

import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentStatus;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Fields are optional; send whichever you want to change. */
public record OrderUpdateRequest(
        OrderStatus status,
        PaymentStatus paymentStatus,
        String estimatedDeliveryTime,
        BigDecimal receivedAmount,
        @Size(max = 60) String refundReference) {
}
