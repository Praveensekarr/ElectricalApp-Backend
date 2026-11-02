package com.balajielectricals.store.service;

import com.balajielectricals.store.exception.BusinessRuleException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Single source of truth for cart/invoice maths. Pure and stateless so it is trivially unit-testable.
 *
 * <p>Rules (mirroring the storefront, but enforced on the server):
 * <ul>
 *   <li>Shelf prices are GST-inclusive.</li>
 *   <li>A line gets the bulk price only when its quantity reaches the product's {@code bulkMinQty}.</li>
 *   <li>A coupon takes a percentage off the subtotal (rounded to a whole rupee) once the subtotal reaches its minimum.</li>
 *   <li>GST is carved out of the discounted total: taxable = total / (1 + rate); the tax is split 50/50 into
 *       CGST + SGST for intra-state sales, or charged entirely as IGST for inter-state sales.</li>
 * </ul>
 */
public class PricingService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWO = new BigDecimal("2");

    /** A cart line together with the catalogue data needed to price it. */
    public record Line(String productId, String name, String brand,
                       BigDecimal price, BigDecimal mrp, BigDecimal bulkPrice, int bulkMinQty, int qty) {
    }

    public record CouponTerms(String code, BigDecimal percent, BigDecimal minOrder) {
    }

    public record PricedLine(String productId, String name, String brand, int qty,
                             BigDecimal mrp, BigDecimal unitPrice, boolean bulkApplied, BigDecimal lineTotal) {
    }

    public record Result(List<PricedLine> lines,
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
    }

    /** The unit price a customer pays for {@code qty} units of this line. */
    public BigDecimal effectiveUnitPrice(Line line) {
        boolean bulk = qualifiesForBulk(line);
        return money(bulk ? line.bulkPrice() : line.price());
    }

    public boolean qualifiesForBulk(Line line) {
        return line.bulkPrice() != null && line.qty() >= line.bulkMinQty();
    }

    public Result price(List<Line> lines, CouponTerms coupon, BigDecimal gstRate,
                        boolean interState, BigDecimal freeDeliveryThreshold) {

        List<PricedLine> priced = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal mrpTotal = BigDecimal.ZERO;

        for (Line line : lines) {
            boolean bulk = qualifiesForBulk(line);
            BigDecimal unit = effectiveUnitPrice(line);
            BigDecimal lineTotal = money(unit.multiply(BigDecimal.valueOf(line.qty())));
            priced.add(new PricedLine(line.productId(), line.name(), line.brand(), line.qty(),
                    money(line.mrp()), unit, bulk, lineTotal));
            subtotal = subtotal.add(lineTotal);
            mrpTotal = mrpTotal.add(line.mrp().multiply(BigDecimal.valueOf(line.qty())));
        }
        subtotal = money(subtotal);

        BigDecimal discount = money(BigDecimal.ZERO);
        String couponCode = null;
        BigDecimal couponPercent = null;
        if (coupon != null) {
            if (subtotal.compareTo(coupon.minOrder()) < 0) {
                throw new BusinessRuleException("COUPON_MIN_ORDER", "Coupon " + coupon.code()
                        + " needs a minimum order of ₹" + coupon.minOrder().stripTrailingZeros().toPlainString());
            }
            // whole-rupee discount, round-half-up (same as the storefront's Math.round)
            discount = money(subtotal.multiply(coupon.percent()).divide(HUNDRED, 0, RoundingMode.HALF_UP));
            couponCode = coupon.code();
            couponPercent = coupon.percent().setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal grandTotal = money(subtotal.subtract(discount));

        BigDecimal divisor = BigDecimal.ONE.add(gstRate.divide(HUNDRED, 6, RoundingMode.HALF_UP));
        BigDecimal taxable = grandTotal.divide(divisor, 2, RoundingMode.HALF_UP);
        BigDecimal gst = money(grandTotal.subtract(taxable));

        BigDecimal cgst;
        BigDecimal sgst;
        BigDecimal igst;
        if (interState) {
            cgst = money(BigDecimal.ZERO);
            sgst = money(BigDecimal.ZERO);
            igst = gst;
        } else {
            cgst = gst.divide(TWO, 2, RoundingMode.HALF_UP);
            sgst = money(gst.subtract(cgst));    // absorbs the odd paisa so the parts always add up
            igst = money(BigDecimal.ZERO);
        }

        BigDecimal savings = money(mrpTotal.subtract(grandTotal));
        boolean freeDelivery = grandTotal.compareTo(freeDeliveryThreshold) >= 0;

        return new Result(List.copyOf(priced), subtotal, couponCode, couponPercent, discount, money(taxable),
                gstRate.setScale(2, RoundingMode.HALF_UP), cgst, sgst, igst, grandTotal, savings,
                freeDelivery, money(freeDeliveryThreshold));
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
