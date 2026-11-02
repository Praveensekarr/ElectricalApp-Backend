package com.balajielectricals.store.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Send exactly one of: {@code stock} (set an absolute count) or {@code delta} (add/remove units). */
public record StockUpdateRequest(
        @Min(0) @Max(1000000) Integer stock,
        @Min(-1000000) @Max(1000000) Integer delta) {
}
