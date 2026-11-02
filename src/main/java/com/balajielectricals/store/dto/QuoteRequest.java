package com.balajielectricals.store.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record QuoteRequest(
        @NotEmpty @Size(max = 100) List<@Valid OrderLineRequest> items,
        @Size(max = 30) String couponCode,
        /** Optional. A GSTIN from another state switches the tax split from CGST+SGST to IGST. */
        @Size(max = 20) String buyerGstin) {
}
