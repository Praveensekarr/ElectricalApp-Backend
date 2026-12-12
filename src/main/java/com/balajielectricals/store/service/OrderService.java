package com.balajielectricals.store.service;

import com.balajielectricals.store.config.StoreProperties;
import com.balajielectricals.store.domain.Customer;
import com.balajielectricals.store.domain.Order;
import com.balajielectricals.store.domain.OrderItem;
import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentStatus;
import com.balajielectricals.store.domain.Product;
import com.balajielectricals.store.dto.CustomerRequest;
import com.balajielectricals.store.dto.OrderLineRequest;
import com.balajielectricals.store.dto.OrderRequest;
import com.balajielectricals.store.dto.OrderResponse;
import com.balajielectricals.store.dto.OrderSummaryResponse;
import com.balajielectricals.store.dto.OrderUpdateRequest;
import com.balajielectricals.store.dto.PageResponse;
import com.balajielectricals.store.dto.PricingResponse;
import com.balajielectricals.store.dto.QuoteRequest;
import com.balajielectricals.store.exception.BusinessRuleException;
import com.balajielectricals.store.exception.ConflictException;
import com.balajielectricals.store.exception.NotFoundException;
import com.balajielectricals.store.repository.CustomerRepository;
import com.balajielectricals.store.repository.OrderRepository;
import com.balajielectricals.store.repository.ProductRepository;
import com.balajielectricals.store.util.Gstin;
import com.balajielectricals.store.util.PhoneNumbers;
import com.balajielectricals.store.event.OrderEvents.OrderCancelledEvent;
import com.balajielectricals.store.event.OrderEvents.OrderConfirmedEvent;
import com.balajielectricals.store.event.OrderEvents.OrderDeliveredEvent;
import com.balajielectricals.store.event.OrderEvents.OrderPlacedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Order checkout, price quotes, invoice generation and the admin order workflow.
 *
 * <p>The browser only ever says which products and how many. Prices, bulk tiers, coupon and tax are all
 * recomputed here from the catalogue, so a tampered request cannot change what is charged.
 */
@Service
public class OrderService {

    private final ProductRepository products;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final InvoiceNumberService invoiceNumbers;
    private final PricingService pricing;
    private final OrderMapper mapper;
    private final StoreProperties store;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;
    private final InvoicePdfGenerator pdfGenerator;

    public OrderService(ProductRepository products, CustomerRepository customers, OrderRepository orders,
                        InvoiceNumberService invoiceNumbers, PricingService pricing, OrderMapper mapper,
                        StoreProperties store, Clock clock, ApplicationEventPublisher eventPublisher,
                        InvoicePdfGenerator pdfGenerator) {
        this.products = products;
        this.customers = customers;
        this.orders = orders;
        this.invoiceNumbers = invoiceNumbers;
        this.pricing = pricing;
        this.mapper = mapper;
        this.store = store;
        this.clock = clock;
        this.eventPublisher = eventPublisher;
        this.pdfGenerator = pdfGenerator;
    }

    // ------------------------------------------------------- public checkout

    /** Prices a cart without saving anything. The storefront shows these numbers in the cart drawer. */
    @Transactional(readOnly = true)
    public PricingResponse quote(QuoteRequest request) {
        String buyerGstin = Gstin.normalizeOrNull(request.buyerGstin());
        return mapper.toPricing(priceCart(request.items(), request.couponCode(), buyerGstin));
    }

    /** Saves the checkout and issues the GST tax invoice record. Stock is reserved when the shop confirms. */
    @Transactional
    public OrderResponse place(OrderRequest request) {
        String requestId = blankToNull(request.clientRequestId());
        if (requestId != null) {
            Optional<Order> existing = orders.findByClientRequestId(requestId);
            if (existing.isPresent()) {
                return mapper.toResponse(existing.get());   // a retry / double click: return the original order
            }
        }

        CustomerRequest buyer = request.customer();
        String phone = PhoneNumbers.normalizeIndianMobile(buyer.phone());
        String buyerGstin = Gstin.normalizeOrNull(buyer.gstin());
        String name = buyer.name().trim();
        String address = buyer.address().trim();

        PricingService.Result totals = priceCart(request.items(), request.couponCode(), buyerGstin);

        Instant now = clock.instant();
        LocalDate invoiceDate = LocalDate.now(clock.withZone(StoreHoursService.IST));

        Customer customer = customers.findByPhone(phone).orElseGet(Customer::new);
        customer.setPhone(phone);
        customer.setName(name);
        customer.setAddress(address);
        customer.setGstin(buyerGstin);
        customer = customers.save(customer);

        Order order = new Order();
        order.setInvoiceNumber(invoiceNumbers.next(invoiceDate));
        order.setInvoiceDate(invoiceDate);
        order.setClientRequestId(requestId);
        order.setCustomer(customer);
        order.setBuyerName(name);
        order.setBuyerPhone(phone);
        order.setBuyerAddress(address);
        order.setBuyerGstin(buyerGstin);
        order.setSellerGstin(store.gstin());
        String fulfillment = firstNonBlank(request.fulfillment(), store.defaultFulfillment());
        order.setFulfillment(fulfillment);
        String defaultEta = fulfillment.toLowerCase(Locale.ROOT).contains("pickup")
                ? "Ready in 45 Mins at Kalangani Store"
                : "Today by 5:00 PM (IST)";
        order.setEstimatedDeliveryTime(defaultEta);
        order.setWhatsappOptIn(request.whatsappOptIn() == null || request.whatsappOptIn());
        if (request.whatsappPhone() != null && !request.whatsappPhone().isBlank()) {
            order.setWhatsappPhone(PhoneNumbers.normalizeIndianMobile(request.whatsappPhone()));
        }
        order.setWhatsappStatus(order.isWhatsappOptIn() ? "PENDING" : "OPTED_OUT");
        order.setCouponCode(totals.couponCode());
        order.setCouponPercent(totals.couponPercent());
        order.setGstRate(totals.gstRate());
        order.setSubtotal(totals.subtotal());
        order.setCouponDiscount(totals.couponDiscount());
        order.setTaxableValue(totals.taxableValue());
        order.setCgst(totals.cgst());
        order.setSgst(totals.sgst());
        order.setIgst(totals.igst());
        order.setGrandTotal(totals.grandTotal());
        order.setTotalSavings(totals.totalSavings());
        order.setFreeDelivery(totals.freeDelivery());
        order.setCreatedAt(now);

        int lineNo = 1;
        for (PricingService.PricedLine line : totals.lines()) {
            order.addItem(new OrderItem(lineNo++, line.productId(), line.name(), line.brand(), line.qty(),
                    line.mrp(), line.unitPrice(), line.bulkApplied(), line.lineTotal()));
        }

        Order saved = orders.save(order);
        if (saved.isWhatsappOptIn()) {
            eventPublisher.publishEvent(new OrderPlacedEvent(saved));
        }

        return mapper.toResponse(saved);
    }

    // ------------------------------------------------------ admin workflow

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryResponse> list(OrderStatus status, PaymentStatus paymentStatus, int page, int size) {
        Specification<Order> spec = (root, query, cb) -> cb.conjunction();
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (paymentStatus != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("paymentStatus"), paymentStatus));
        }
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        Page<Order> result = orders.findAll(spec, pageable);
        return PageResponse.of(result, mapper::toSummary);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long id) {
        return mapper.toResponse(find(id));
    }

    @Transactional
    public OrderResponse update(Long id, OrderUpdateRequest request) {
        if (request.status() == null && request.paymentStatus() == null && request.estimatedDeliveryTime() == null) {
            throw new BusinessRuleException("NOTHING_TO_UPDATE", "Send 'status', 'paymentStatus' and/or 'estimatedDeliveryTime'");
        }
        Order order = find(id);
        Instant now = clock.instant();

        if (request.estimatedDeliveryTime() != null && !request.estimatedDeliveryTime().isBlank()) {
            order.setEstimatedDeliveryTime(request.estimatedDeliveryTime().trim());
        }

        // payment first, so one request can say { status: CANCELLED, paymentStatus: PENDING } for a refund
        if (request.paymentStatus() != null && request.paymentStatus() != order.getPaymentStatus()) {
            order.setPaymentStatus(request.paymentStatus());
            order.setPaidAt(request.paymentStatus() == PaymentStatus.PAID ? now : null);
        }
        if (request.status() != null && request.status() != order.getStatus()) {
            OrderStatus oldStatus = order.getStatus();
            changeStatus(order, request.status(), now);
            if (request.status() == OrderStatus.CONFIRMED) {
                eventPublisher.publishEvent(new OrderConfirmedEvent(order));
            } else if (request.status() == OrderStatus.DELIVERED) {
                eventPublisher.publishEvent(new OrderDeliveredEvent(order));
            } else if (request.status() == OrderStatus.CANCELLED) {
                eventPublisher.publishEvent(new OrderCancelledEvent(order));
            }
        }

        if (order.getStatus() == OrderStatus.CANCELLED && order.getPaymentStatus() == PaymentStatus.PAID) {
            throw new ConflictException("PAID_ORDER_CANCELLED",
                    "A paid order cannot be cancelled until its payment is reset to PENDING (refund recorded)");
        }
        return mapper.toResponse(order);
    }

    @Transactional
    public OrderResponse resendWhatsApp(Long id) {
        Order order = find(id);
        if (!order.isWhatsappOptIn()) {
            order.setWhatsappOptIn(true);
        }
        order.setWhatsappStatus("PENDING");
        order.setWhatsappError(null);
        orders.save(order);

        if (order.getStatus() == OrderStatus.CONFIRMED || order.getStatus() == OrderStatus.DELIVERED) {
            eventPublisher.publishEvent(new OrderConfirmedEvent(order));
        } else {
            eventPublisher.publishEvent(new OrderPlacedEvent(order));
        }
        return mapper.toResponse(order);
    }

    @Transactional(readOnly = true)
    public byte[] getInvoicePdf(Long id) {
        return pdfGenerator.generateInvoicePdf(find(id));
    }

    // --------------------------------------------------------------- helpers

    private void changeStatus(Order order, OrderStatus target, Instant now) {
        OrderStatus current = order.getStatus();
        if (!current.canTransitionTo(target)) {
            throw new ConflictException("ILLEGAL_STATUS_CHANGE",
                    "An order cannot go from " + current + " to " + target);
        }
        if (target == OrderStatus.CONFIRMED) {
            reserveStock(order, now);
        } else if (target == OrderStatus.CANCELLED && current == OrderStatus.CONFIRMED) {
            restoreStock(order, now);
        }
        order.setStatus(target);
    }

    /** Deducts every line atomically. Any shortfall throws and rolls back the whole confirmation. */
    private void reserveStock(Order order, Instant now) {
        for (OrderItem item : sortedByProduct(order)) {
            int updated = products.decrementStock(item.getProductId(), item.getQuantity(), now);
            if (updated == 0) {
                throw new ConflictException("INSUFFICIENT_STOCK",
                        "Not enough stock to confirm: " + item.getProductName() + " (" + item.getProductId() + ")");
            }
        }
    }

    private void restoreStock(Order order, Instant now) {
        for (OrderItem item : sortedByProduct(order)) {
            products.incrementStock(item.getProductId(), item.getQuantity(), now);
        }
    }

    /** A fixed lock order avoids deadlocks between two orders that share products. */
    private static List<OrderItem> sortedByProduct(Order order) {
        return order.getItems().stream().sorted(Comparator.comparing(OrderItem::getProductId)).toList();
    }

    private PricingService.Result priceCart(List<OrderLineRequest> items, String couponCode, String buyerGstin) {
        // merge repeated lines for the same product
        Map<String, Integer> quantities = new LinkedHashMap<>();
        for (OrderLineRequest item : items) {
            quantities.merge(item.productId().trim().toUpperCase(Locale.ROOT), item.qty(), Integer::sum);
        }

        Map<String, Product> catalogue = products.findAllById(quantities.keySet()).stream()
                .collect(Collectors.toMap(Product::getId, p -> p));

        List<String> unavailable = quantities.keySet().stream()
                .filter(id -> !catalogue.containsKey(id) || !catalogue.get(id).isActive())
                .toList();
        if (!unavailable.isEmpty()) {
            throw new BusinessRuleException("PRODUCT_UNAVAILABLE",
                    "These items are no longer available: " + String.join(", ", unavailable));
        }

        List<PricingService.Line> lines = quantities.entrySet().stream().map(entry -> {
            Product p = catalogue.get(entry.getKey());
            int qty = entry.getValue();
            if (qty > p.getStock()) {
                throw new ConflictException("INSUFFICIENT_STOCK", p.getStock() == 0
                        ? p.getName() + " is out of stock"
                        : "Only " + p.getStock() + " unit(s) of " + p.getName() + " in stock");
            }
            return new PricingService.Line(p.getId(), p.getName(), p.getBrand(), p.getPrice(), p.getMrp(),
                    p.getBulkPrice(), p.getBulkMinQty(), qty);
        }).toList();

        boolean interState = buyerGstin != null && !Gstin.stateCode(buyerGstin).equals(store.stateCode());
        return pricing.price(lines, couponTerms(couponCode), store.gstRate(), interState,
                store.freeDeliveryThreshold());
    }

    private PricingService.CouponTerms couponTerms(String couponCode) {
        if (couponCode == null || couponCode.isBlank()) {
            return null;
        }
        String code = couponCode.trim().toUpperCase(Locale.ROOT);
        StoreProperties.Coupon coupon = store.coupons().get(code);
        if (coupon == null) {
            throw new BusinessRuleException("INVALID_COUPON", "Invalid coupon code");
        }
        return new PricingService.CouponTerms(code, coupon.percent(), coupon.minOrder());
    }

    private Order find(Long id) {
        return orders.findById(id).orElseThrow(() -> new NotFoundException("Order " + id + " not found"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String firstNonBlank(String preferred, String fallback) {
        String value = blankToNull(preferred);
        return value != null ? value : blankToNull(fallback);
    }
}
