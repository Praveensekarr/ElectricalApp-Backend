package com.balajielectricals.store.service;

import com.balajielectricals.store.config.StoreProperties;
import com.balajielectricals.store.domain.Order;
import com.balajielectricals.store.domain.OrderItem;
import com.balajielectricals.store.dto.OrderPaymentStatusResponse;
import com.balajielectricals.store.dto.OrderResponse;
import com.balajielectricals.store.dto.OrderSummaryResponse;
import com.balajielectricals.store.dto.PricingResponse;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class OrderMapper {

    private final StoreProperties store;

    public OrderMapper(StoreProperties store) {
        this.store = store;
    }

    public PricingResponse toPricing(PricingService.Result r) {
        List<PricingResponse.Line> lines = r.lines().stream()
                .map(l -> new PricingResponse.Line(l.productId(), l.name(), l.brand(), l.qty(),
                        l.mrp(), l.unitPrice(), l.bulkApplied(), l.lineTotal()))
                .toList();
        return new PricingResponse(lines, r.subtotal(), r.couponCode(), r.couponPercent(), r.couponDiscount(),
                r.taxableValue(), r.gstRate(), r.cgst(), r.sgst(), r.igst(), r.grandTotal(), r.totalSavings(),
                r.freeDelivery(), r.freeDeliveryThreshold());
    }

    /** Rebuilds the pricing block from the figures stored on the order, never from today's catalogue. */
    public PricingResponse toPricing(Order o) {
        List<PricingResponse.Line> lines = o.getItems().stream()
                .map((OrderItem i) -> new PricingResponse.Line(i.getProductId(), i.getProductName(), i.getBrand(),
                        i.getQuantity(), i.getMrp(), i.getUnitPrice(), i.isBulkApplied(), i.getLineTotal()))
                .toList();
        return new PricingResponse(lines, o.getSubtotal(), o.getCouponCode(), o.getCouponPercent(),
                o.getCouponDiscount(), o.getTaxableValue(), o.getGstRate(), o.getCgst(), o.getSgst(), o.getIgst(),
                o.getGrandTotal(), o.getTotalSavings(), o.isFreeDelivery(), store.freeDeliveryThreshold());
    }

    public OrderResponse toCustomerResponse(Order o) {
        return toResponse(o, o.getPublicToken());
    }

    public OrderResponse toResponse(Order o) {
        return toResponse(o, null);
    }

    private OrderResponse toResponse(Order o, String publicToken) {
        return new OrderResponse(
                o.getId(), o.getOrderRef(), publicToken, o.getInvoiceNumber(), o.getInvoiceDate(),
                o.getStatus(), o.getPaymentMethod(), o.getPaymentStatus(), o.getPaidAt(),
                o.getPaidAmount(), o.getPaidBy(),
                new OrderResponse.Seller(store.name(), store.address(), store.phones(), o.getSellerGstin()),
                new OrderResponse.Buyer(o.getBuyerName(), o.getBuyerPhone(), o.getBuyerAddress(), o.getBuyerGstin()),
                o.getFulfillment(), toPricing(o), o.getCreatedAt(),
                o.isWhatsappOptIn(), o.getWhatsappPhone(), o.getEstimatedDeliveryTime(), o.getWhatsappStatus(),
                o.getUpiReference(), o.getPaymentReportedAt(),
                o.getRefundReference(), o.getRefundedBy(), o.getRefundedAt());
    }

    public OrderSummaryResponse toSummary(Order o) {
        return new OrderSummaryResponse(o.getId(), o.getOrderRef(), o.getInvoiceNumber(), o.getInvoiceDate(),
                o.getStatus(), o.getPaymentMethod(), o.getPaymentStatus(),
                o.getBuyerName(), o.getBuyerPhone(), o.getGrandTotal(), o.getCreatedAt(),
                o.getEstimatedDeliveryTime(), o.getWhatsappStatus(), o.getUpiReference(), o.getPaymentReportedAt(),
                o.getPaidAmount(), o.getPaidBy(), o.getPaidAt(),
                o.getRefundReference(), o.getRefundedBy(), o.getRefundedAt());
    }

    public OrderPaymentStatusResponse toPaymentStatus(Order o) {
        return new OrderPaymentStatusResponse(
                o.getId(), o.getOrderRef(), o.getInvoiceNumber(), o.getInvoiceDate(),
                o.getStatus(), o.getPaymentMethod(), o.getPaymentStatus(),
                o.getPaidAt(), o.getPaidAmount(), o.getPaidBy(),
                o.getUpiReference(), o.getPaymentReportedAt(),
                o.getRefundReference(), o.getRefundedBy(), o.getRefundedAt());
    }
}
