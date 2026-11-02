package com.balajielectricals.store.dto;

import java.math.BigDecimal;
import java.util.List;

/** Server-computed totals. The storefront should display these numbers instead of computing its own. */
public record PricingResponse(
        List<Line> lines,
        BigDecimal subtotal,
        String couponCode,
        BigDecimal couponPercent,
        BigDecimal couponDiscount,
        BigDecimal taxableValue,
        BigDecimal gstRate,
        BigDecimal cgst,
        BigDecimal sgst,
        BigDecimal igst,
        BigDecimal grandTotal,
        BigDecimal totalSavings,
        boolean freeDelivery,
        BigDecimal freeDeliveryThreshold) {

    public record Line(String productId, String name, String brand, int qty,
                       BigDecimal mrp, BigDecimal unitPrice, boolean bulkApplied, BigDecimal lineTotal) {
    }
}
