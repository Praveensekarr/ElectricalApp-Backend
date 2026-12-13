package com.balajielectricals.store.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ReportPaymentRequest(
        @NotBlank(message = "UTR is required")
        @Pattern(regexp = "^\\d{12}$", message = "Enter the 12-digit UTR")
        String upiReference) {
}
