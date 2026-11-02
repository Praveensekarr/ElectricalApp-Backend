package com.balajielectricals.store.service;

import com.balajielectricals.store.exception.BusinessRuleException;
import com.balajielectricals.store.service.PricingService.CouponTerms;
import com.balajielectricals.store.service.PricingService.Line;
import com.balajielectricals.store.service.PricingService.Result;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PricingServiceTest {

    private static final BigDecimal GST = new BigDecimal("18");
    private static final BigDecimal FREE_DELIVERY = new BigDecimal("10000");
    private static final CouponTerms BALAJI5 = new CouponTerms("BALAJI5", new BigDecimal("5"), new BigDecimal("2000"));

    private final PricingService pricing = new PricingService();

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    /** Finolex 1.5 sq mm wire from the seed catalogue: price 1850, mrp 2290, bulk 1760 from 5 units. */
    private static Line wire(int qty) {
        return new Line("BE-101", "Finolex FRLS 1.5", "Finolex Cables", d("1850.00"), d("2290.00"), d("1760.00"), 5, qty);
    }

    private static Line mcb(int qty) {
        return new Line("BE-105", "Schneider Acti9 16A", "Schneider Electric", d("195.00"), d("265.00"), d("178.00"), 12, qty);
    }

    @Test
    void singleItemSplitsGstInclusivePriceIntoCgstAndSgst() {
        Result r = pricing.price(List.of(wire(1)), null, GST, false, FREE_DELIVERY);

        assertEquals(d("1850.00"), r.subtotal());
        assertEquals(d("1850.00"), r.grandTotal());
        assertEquals(d("1567.80"), r.taxableValue());
        assertEquals(d("141.10"), r.cgst());
        assertEquals(d("141.10"), r.sgst());
        assertEquals(d("0.00"), r.igst());
        assertEquals(d("440.00"), r.totalSavings());     // 2290 - 1850
        assertFalse(r.freeDelivery());
    }

    @Test
    void taxPartsAlwaysAddUpToTheGrandTotal() {
        for (int qty = 1; qty <= 40; qty++) {
            for (Line line : List.of(wire(qty), mcb(qty))) {
                Result r = pricing.price(List.of(line), null, GST, false, FREE_DELIVERY);
                BigDecimal sum = r.taxableValue().add(r.cgst()).add(r.sgst()).add(r.igst());
                assertEquals(0, sum.compareTo(r.grandTotal()), "qty " + qty + " " + line.productId());
            }
        }
    }

    @Test
    void oddPaisaGoesToSgst() {
        // 195 -> taxable 165.25, gst 29.75 -> cgst 14.88 (half-up), sgst 14.87
        Result r = pricing.price(List.of(mcb(1)), null, GST, false, FREE_DELIVERY);
        assertEquals(d("165.25"), r.taxableValue());
        assertEquals(d("14.88"), r.cgst());
        assertEquals(d("14.87"), r.sgst());
    }

    @Test
    void bulkPriceAppliesOnlyAtOrAboveMinimumQuantity() {
        assertEquals(d("1850.00"), pricing.effectiveUnitPrice(wire(4)));
        assertEquals(d("1760.00"), pricing.effectiveUnitPrice(wire(5)));
        assertEquals(d("1760.00"), pricing.effectiveUnitPrice(wire(50)));

        Result four = pricing.price(List.of(wire(4)), null, GST, false, FREE_DELIVERY);
        assertFalse(four.lines().get(0).bulkApplied());
        assertEquals(d("7400.00"), four.subtotal());

        Result five = pricing.price(List.of(wire(5)), null, GST, false, FREE_DELIVERY);
        assertTrue(five.lines().get(0).bulkApplied());
        assertEquals(d("8800.00"), five.subtotal());
    }

    @Test
    void couponTakesWholeRupeeDiscountAndRecomputesTax() {
        // BE-102 style basket: 2950 -> 5% = 147.50 -> rounds half-up to 148 (JS Math.round parity)
        Line power = new Line("BE-102", "Finolex 2.5", "Finolex Cables", d("2950.00"), d("3580.00"), d("2820.00"), 5, 1);
        Result r = pricing.price(List.of(power), BALAJI5, GST, false, FREE_DELIVERY);

        assertEquals(d("2950.00"), r.subtotal());
        assertEquals(d("148.00"), r.couponDiscount());
        assertEquals(d("2802.00"), r.grandTotal());
        assertEquals("BALAJI5", r.couponCode());
        assertEquals(d("5.00"), r.couponPercent());
        assertEquals(d("2374.58"), r.taxableValue());
    }

    @Test
    void couponBelowMinimumOrderIsRejected() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> pricing.price(List.of(mcb(1)), BALAJI5, GST, false, FREE_DELIVERY));
        assertEquals("COUPON_MIN_ORDER", ex.getCode());
        assertEquals(422, ex.getStatus());
    }

    @Test
    void interStateSaleIsAllIgst() {
        Result r = pricing.price(List.of(wire(1)), null, GST, true, FREE_DELIVERY);
        assertEquals(d("0.00"), r.cgst());
        assertEquals(d("0.00"), r.sgst());
        assertEquals(d("282.20"), r.igst());
        assertEquals(d("1567.80"), r.taxableValue());
    }

    @Test
    void freeDeliveryFromTenThousand() {
        assertFalse(pricing.price(List.of(wire(5)), null, GST, false, FREE_DELIVERY).freeDelivery()); // 8800
        assertTrue(pricing.price(List.of(wire(6)), null, GST, false, FREE_DELIVERY).freeDelivery());  // 10560
    }

    @Test
    void freeDeliveryIsDecidedAfterTheCouponDiscount() {
        // 10,500 subtotal would qualify, but 5% off brings it to 9,975
        Line big = new Line("X", "Bulk item", "Brand", d("10500.00"), d("12000.00"), d("10000.00"), 5, 1);
        Result r = pricing.price(List.of(big), BALAJI5, GST, false, FREE_DELIVERY);
        assertEquals(d("9975.00"), r.grandTotal());
        assertFalse(r.freeDelivery());
    }
}
