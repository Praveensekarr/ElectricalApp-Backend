package com.balajielectricals.store.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The client sends only WHAT and HOW MANY. Prices always come from the server's catalogue. */
public record OrderLineRequest(
        @NotBlank @Size(max = 20) String productId,
        @Min(1) @Max(10000) int qty) {
}
