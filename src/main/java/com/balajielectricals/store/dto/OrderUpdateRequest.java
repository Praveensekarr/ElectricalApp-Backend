package com.balajielectricals.store.dto;

import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentStatus;

/** Fields are optional; send whichever you want to change. */
public record OrderUpdateRequest(OrderStatus status, PaymentStatus paymentStatus, String estimatedDeliveryTime) {
}
