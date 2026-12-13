package com.balajielectricals.store.service;

import com.balajielectricals.store.config.AppProperties;
import com.balajielectricals.store.config.StoreProperties;
import com.balajielectricals.store.domain.Customer;
import com.balajielectricals.store.domain.Order;
import com.balajielectricals.store.domain.OrderItem;
import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentMethod;
import com.balajielectricals.store.domain.PaymentStatus;
import com.balajielectricals.store.domain.Product;
import com.balajielectricals.store.dto.CustomerRequest;
import com.balajielectricals.store.dto.OrderLineRequest;
import com.balajielectricals.store.dto.OrderPaymentStatusResponse;
import com.balajielectricals.store.dto.OrderRequest;
import com.balajielectricals.store.dto.OrderResponse;
import com.balajielectricals.store.dto.OrderSummaryResponse;
import com.balajielectricals.store.dto.OrderUpdateRequest;
import com.balajielectricals.store.dto.PageResponse;
import com.balajielectricals.store.dto.PricingResponse;
import com.balajielectricals.store.dto.QuoteRequest;
import com.balajielectricals.store.dto.ReportPaymentRequest;
import com.balajielectricals.store.event.OrderEvents.OrderCancelledEvent;
import com.balajielectricals.store.event.OrderEvents.OrderConfirmedEvent;
import com.balajielectricals.store.event.OrderEvents.OrderDeliveredEvent;
import com.balajielectricals.store.event.OrderEvents.OrderPaidEvent;
import com.balajielectricals.store.event.OrderEvents.OrderPlacedEvent;
import com.balajielectricals.store.event.OrderEvents.OrderRefundedEvent;
import com.balajielectricals.store.event.OrderEvents.PaymentReportedEvent;
import com.balajielectricals.store.exception.BusinessRuleException;
import com.balajielectricals.store.exception.ConflictException;
import com.balajielectricals.store.exception.NotFoundException;
import com.balajielectricals.store.repository.CustomerRepository;
import com.balajielectricals.store.repository.OrderRepository;
import com.balajielectricals.store.repository.ProductRepository;
import com.balajielectricals.store.util.Gstin;
import com.balajielectricals.store.util.PhoneNumbers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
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

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final char[] ORDER_REF_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ".toCharArray();
    private static final int MAX_OPEN_UNPAID_ORDERS = 2;

    private final ProductRepository products;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final InvoiceNumberService invoiceNumbers;
    private final PricingService pricing;
    private final OrderMapper mapper;
    private final StoreProperties store;
    private final AppProperties appProperties;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;
    private final InvoicePdfGenerator pdfGenerator;
    private final SecureRandom secureRandom = new SecureRandom();

    public OrderService(ProductRepository products, CustomerRepository customers, OrderRepository orders,
                        InvoiceNumberService invoiceNumbers, PricingService pricing, OrderMapper mapper,
                        StoreProperties store, AppProperties appProperties, Clock clock,
                        ApplicationEventPublisher eventPublisher, InvoicePdfGenerator pdfGenerator) {
        this.products = products;
        this.customers = customers;
        this.orders = orders;
        this.invoiceNumbers = invoiceNumbers;
        this.pricing = pricing;
        this.mapper = mapper;
        this.store = store;
        this.appProperties = appProperties;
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

    /** Saves the checkout with a temporary orderRef; invoiceNumber is assigned after payment (or cash confirm). */
    @Transactional
    public OrderResponse place(OrderRequest request) {
        String requestId = blankToNull(request.clientRequestId());
        if (requestId != null) {
            Optional<Order> existing = orders.findByClientRequestId(requestId);
            if (existing.isPresent()) {
                return mapper.toCustomerResponse(existing.get());
            }
        }

        CustomerRequest buyer = request.customer();
        String phone = PhoneNumbers.normalizeIndianMobile(buyer.phone());
        if (orders.countByBuyerPhoneAndStatusAndPaymentStatus(phone, OrderStatus.PLACED, PaymentStatus.PENDING)
                >= MAX_OPEN_UNPAID_ORDERS) {
            throw new ConflictException("TOO_MANY_OPEN_ORDERS",
                    "You already have 2 open unpaid orders. Please complete payment or cancel an existing order first.");
        }

        String buyerGstin = Gstin.normalizeOrNull(buyer.gstin());
        String name = buyer.name().trim();
        String address = buyer.address().trim();

        PricingService.Result totals = priceCart(request.items(), request.couponCode(), buyerGstin);

        Instant now = clock.instant();

        Customer customer = customers.findByPhone(phone).orElseGet(Customer::new);
        customer.setPhone(phone);
        customer.setName(name);
        customer.setAddress(address);
        customer.setGstin(buyerGstin);
        customer = customers.save(customer);

        Order order = new Order();
        order.setOrderRef(generateOrderRef());
        order.setPublicToken(generatePublicToken());
        order.setClientRequestId(requestId);
        order.setCustomer(customer);
        order.setBuyerName(name);
        order.setBuyerPhone(phone);
        order.setBuyerAddress(address);
        order.setBuyerGstin(buyerGstin);
        order.setSellerGstin(store.gstin());
        order.setPaymentMethod(request.paymentMethod() != null ? request.paymentMethod() : PaymentMethod.UPI);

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

        return mapper.toCustomerResponse(saved);
    }

    @Transactional(readOnly = true)
    public OrderResponse getForCustomer(Long id, String token) {
        return mapper.toCustomerResponse(findForCustomer(id, token));
    }

    @Transactional(readOnly = true)
    public OrderPaymentStatusResponse getPaymentStatus(Long id, String token) {
        return mapper.toPaymentStatus(findForCustomer(id, token));
    }

    @Transactional
    public OrderPaymentStatusResponse reportPayment(Long id, String token, ReportPaymentRequest request) {
        Order order = findForCustomer(id, token);
        if (order.getPaymentMethod() != PaymentMethod.UPI) {
            throw new ConflictException("INVALID_PAYMENT_METHOD", "UTR reporting is only for UPI orders");
        }
        if (order.getStatus() != OrderStatus.PLACED || order.getPaymentStatus() != PaymentStatus.PENDING) {
            throw new ConflictException("INVALID_ORDER_STATE",
                    "Payment can only be reported while order is PLACED and payment is PENDING");
        }

        String ref = request.upiReference().trim();
        if (ref.equals(order.getUpiReference())) {
            return mapper.toPaymentStatus(order);
        }
        if (orders.existsByUpiReferenceAndIdNot(ref, order.getId())) {
            throw new ConflictException("UTR_USED", "This UTR has already been used on another order");
        }

        order.setUpiReference(ref);
        if (order.getPaymentReportedAt() == null) {
            order.setPaymentReportedAt(clock.instant());
        }

        try {
            Order saved = orders.saveAndFlush(order);
            eventPublisher.publishEvent(new PaymentReportedEvent(saved));
            return mapper.toPaymentStatus(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("UTR_USED", "This UTR has already been used on another order");
        }
    }

    @Transactional
    public OrderResponse cancelByCustomer(Long id, String token) {
        Order order = findForCustomer(id, token);
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return mapper.toCustomerResponse(order);
        }
        if (order.getStatus() != OrderStatus.PLACED || order.getPaymentStatus() != PaymentStatus.PENDING) {
            throw new ConflictException("CANNOT_CANCEL",
                    "Only pending unpaid orders can be cancelled here. Please contact the store for assistance.");
        }
        if (order.getPaymentReportedAt() != null || order.getUpiReference() != null) {
            throw new ConflictException("PAYMENT_REPORTED",
                    "Payment already reported. Please contact the store to cancel or get a refund.");
        }
        order.setStatus(OrderStatus.CANCELLED);
        Order saved = orders.save(order);
        eventPublisher.publishEvent(new OrderCancelledEvent(saved));
        return mapper.toCustomerResponse(saved);
    }

    @Transactional(readOnly = true)
    public byte[] getCustomerInvoicePdf(Long id, String token) {
        Order order = findForCustomer(id, token);
        boolean unlocked = order.getStatus() != OrderStatus.CANCELLED
                && (order.getPaymentStatus() == PaymentStatus.PAID || order.getStatus() == OrderStatus.CONFIRMED);
        if (!unlocked || order.getInvoiceNumber() == null) {
            throw new ConflictException("PAYMENT_PENDING", "Invoice is available after payment is verified");
        }
        return pdfGenerator.generateInvoicePdf(order);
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
    public OrderResponse update(Long id, OrderUpdateRequest request, String adminUsername) {
        if (request.status() == null && request.paymentStatus() == null
                && request.estimatedDeliveryTime() == null && request.receivedAmount() == null
                && request.refundReference() == null) {
            throw new BusinessRuleException("NOTHING_TO_UPDATE",
                    "Send 'status', 'paymentStatus', 'estimatedDeliveryTime', 'receivedAmount' and/or 'refundReference'");
        }
        Order order = find(id);
        Instant now = clock.instant();
        String actor = blankToNull(adminUsername) != null ? adminUsername.trim() : "admin";

        if (request.estimatedDeliveryTime() != null && !request.estimatedDeliveryTime().isBlank()) {
            order.setEstimatedDeliveryTime(request.estimatedDeliveryTime().trim());
        }

        boolean markedPaidNow = false;
        boolean markedRefundedNow = false;
        if (request.paymentStatus() != null && request.paymentStatus() != order.getPaymentStatus()) {
            PaymentStatus currentPay = order.getPaymentStatus();
            PaymentStatus targetPay = request.paymentStatus();

            if (currentPay == PaymentStatus.PAID && targetPay == PaymentStatus.PENDING) {
                throw new ConflictException("ILLEGAL_PAYMENT_CHANGE",
                        "A paid order cannot be moved back to PENDING; cancel it to initiate a refund");
            }

            if (targetPay == PaymentStatus.PAID) {
                if (currentPay != PaymentStatus.PENDING) {
                    throw new ConflictException("ILLEGAL_PAYMENT_CHANGE",
                            "Payment cannot go from " + currentPay + " to PAID");
                }
                if (request.receivedAmount() == null || request.receivedAmount().compareTo(order.getGrandTotal()) != 0) {
                    throw new ConflictException("AMOUNT_MISMATCH",
                            "Received amount must equal order total ₹" + order.getGrandTotal());
                }
                order.setPaidAt(now);
                order.setPaidAmount(request.receivedAmount());
                order.setPaidBy(actor);
                if (order.getStatus() == OrderStatus.CANCELLED) {
                    order.setPaymentStatus(PaymentStatus.REFUND_PENDING);
                } else {
                    order.setPaymentStatus(PaymentStatus.PAID);
                    if (order.getInvoiceNumber() == null) {
                        LocalDate paidDate = LocalDate.now(clock.withZone(StoreHoursService.IST));
                        order.setInvoiceNumber(invoiceNumbers.next(paidDate));
                        order.setInvoiceDate(paidDate);
                    }
                    markedPaidNow = true;
                }
            } else if (targetPay == PaymentStatus.REFUNDED) {
                if (currentPay != PaymentStatus.REFUND_PENDING) {
                    throw new ConflictException("ILLEGAL_PAYMENT_CHANGE",
                            "Order must be in REFUND_PENDING state before marking refunded");
                }
                String refundRef = blankToNull(request.refundReference());
                if (refundRef == null) {
                    throw new BusinessRuleException("REFUND_REF_REQUIRED",
                            "Enter the refund reference / UTR before marking refunded");
                }
                order.setPaymentStatus(PaymentStatus.REFUNDED);
                order.setRefundReference(refundRef);
                order.setRefundedBy(actor);
                order.setRefundedAt(now);
                markedRefundedNow = true;
            } else {
                throw new ConflictException("ILLEGAL_PAYMENT_CHANGE",
                        "Payment cannot go from " + currentPay + " to " + targetPay);
            }
        }

        if (request.status() != null && request.status() != order.getStatus()) {
            changeStatus(order, request.status(), now);
            if (request.status() == OrderStatus.CONFIRMED) {
                eventPublisher.publishEvent(new OrderConfirmedEvent(order));
            } else if (request.status() == OrderStatus.DELIVERED) {
                eventPublisher.publishEvent(new OrderDeliveredEvent(order));
            } else if (request.status() == OrderStatus.CANCELLED) {
                eventPublisher.publishEvent(new OrderCancelledEvent(order));
            }
        }

        if (markedPaidNow) {
            eventPublisher.publishEvent(new OrderPaidEvent(order));
        }
        if (markedRefundedNow) {
            eventPublisher.publishEvent(new OrderRefundedEvent(order));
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
        Order order = find(id);
        if (order.getInvoiceNumber() == null) {
            throw new ConflictException("PAYMENT_PENDING", "Invoice is available after payment is verified");
        }
        return pdfGenerator.generateInvoicePdf(order);
    }

    /** Auto-cancels abandoned unpaid orders past expiry (exempting orders where customer reported UTR). */
    @Transactional
    public int expireUnpaidOrders() {
        Instant now = clock.instant();
        Instant upiCutoff = now.minus(Duration.ofMinutes(appProperties.orders().unpaidExpiryMinutes()));
        Instant cashCutoff = now.minus(Duration.ofMinutes(appProperties.orders().unpaidExpiryMinutesCash()));
        List<Order> expired = orders.findExpiredUnpaidOrders(upiCutoff, cashCutoff);
        for (Order order : expired) {
            order.setStatus(OrderStatus.CANCELLED);
        }
        if (!expired.isEmpty()) {
            orders.saveAll(expired);
            log.info("Auto-cancelled {} expired unpaid order(s)", expired.size());
        }
        return expired.size();
    }

    // --------------------------------------------------------------- helpers

    private Order findForCustomer(Long id, String token) {
        if (token == null || token.isBlank()) {
            throw new NotFoundException("Order " + id + " not found");
        }
        Order order = find(id);
        if (order.getPublicToken() == null
                || !MessageDigest.isEqual(
                        order.getPublicToken().getBytes(StandardCharsets.UTF_8),
                        token.getBytes(StandardCharsets.UTF_8))) {
            throw new NotFoundException("Order " + id + " not found");
        }
        return order;
    }

    private void changeStatus(Order order, OrderStatus target, Instant now) {
        OrderStatus current = order.getStatus();
        if (!current.canTransitionTo(target)) {
            throw new ConflictException("ILLEGAL_STATUS_CHANGE",
                    "An order cannot go from " + current + " to " + target);
        }
        if (target == OrderStatus.CONFIRMED) {
            if (order.getPaymentMethod() != PaymentMethod.CASH_AT_STORE
                    && order.getPaymentStatus() != PaymentStatus.PAID) {
                throw new ConflictException("PAYMENT_NOT_VERIFIED",
                        "Mark the payment as received before confirming");
            }
            if (order.getPaymentMethod() == PaymentMethod.CASH_AT_STORE && order.getInvoiceNumber() == null) {
                LocalDate confirmDate = LocalDate.now(clock.withZone(StoreHoursService.IST));
                order.setInvoiceNumber(invoiceNumbers.next(confirmDate));
                order.setInvoiceDate(confirmDate);
            }
            reserveStock(order, now);
        } else if (target == OrderStatus.CANCELLED) {
            if (current == OrderStatus.CONFIRMED) {
                restoreStock(order, now);
            }
            if (order.getPaymentStatus() == PaymentStatus.PAID) {
                order.setPaymentStatus(PaymentStatus.REFUND_PENDING);
            }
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

    private String generatePublicToken() {
        byte[] bytes = new byte[18];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String generateOrderRef() {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder("BE-ORD-");
            for (int i = 0; i < 6; i++) {
                sb.append(ORDER_REF_ALPHABET[secureRandom.nextInt(ORDER_REF_ALPHABET.length)]);
            }
            String ref = sb.toString();
            if (!orders.existsByOrderRef(ref)) {
                return ref;
            }
        }
        throw new IllegalStateException("Unable to generate unique orderRef");
    }

    private PricingService.Result priceCart(List<OrderLineRequest> items, String couponCode, String buyerGstin) {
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
