package com.balajielectricals.store.dto;

import com.balajielectricals.store.domain.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record OrderRequest(
        @NotNull @Valid CustomerRequest customer,
        @NotEmpty @Size(max = 100) List<@Valid OrderLineRequest> items,
        @Size(max = 30) String couponCode,
        @Size(max = 200) String fulfillment,
        /** Optional random id (e.g. a UUID) generated per checkout attempt; makes retries and double-clicks safe. */
        @Size(max = 64) String clientRequestId,
        Boolean whatsappOptIn,
        @Size(max = 15) String whatsappPhone,
        PaymentMethod paymentMethod) {
}
