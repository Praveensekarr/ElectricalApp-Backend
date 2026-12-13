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
import com.balajielectricals.store.dto.OrderUpdateRequest;
import com.balajielectricals.store.dto.ReportPaymentRequest;
import com.balajielectricals.store.event.OrderEvents.OrderRefundedEvent;
import com.balajielectricals.store.exception.ConflictException;
import com.balajielectricals.store.exception.NotFoundException;
import com.balajielectricals.store.repository.CustomerRepository;
import com.balajielectricals.store.repository.OrderRepository;
import com.balajielectricals.store.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServicePaymentSecurityTest {

    @Mock private ProductRepository products;
    @Mock private CustomerRepository customers;
    @Mock private OrderRepository orders;
    @Mock private InvoiceNumberService invoiceNumbers;
    @Mock private ApplicationEventPublisher eventPublisher;

    private OrderService service;
    private Clock clock;

    @BeforeEach
    void setUp() {
        StoreProperties store = new StoreProperties(
                "Balaji Electricals",
                "7/149, Main Road, Kalangani, Namakkal",
                "33BIBPR8021G1ZH",
                List.of("94421 90934"),
                "BE",
                new BigDecimal("18"),
                new BigDecimal("10000"),
                "Same-Day Site Delivery",
                Map.of()
        );
        AppProperties app = new AppProperties(
                new AppProperties.Jwt("12345678901234567890123456789012", "balaji-api", 480),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Admin("manager", "strongpassword123"),
                new AppProperties.RateLimit(10, 12),
                new AppProperties.WhatsApp("mock", "", "", "v20.0", "919442190934", true),
                new AppProperties.Orders(30, 1440),
                "http://localhost:5173"
        );
        clock = Clock.fixed(Instant.parse("2026-12-12T06:00:00Z"), ZoneOffset.UTC);
        service = new OrderService(
                products,
                customers,
                orders,
                invoiceNumbers,
                new PricingService(),
                new OrderMapper(store),
                store,
                app,
                clock,
                eventPublisher,
                new InvoicePdfGenerator(store)
        );

        lenient().when(customers.findByPhone(any())).thenReturn(Optional.empty());
        lenient().when(customers.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(orders.existsByOrderRef(any())).thenReturn(false);
        lenient().when(orders.save(any())).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            if (o.getId() == null) ReflectionTestUtils.setField(o, "id", 1L);
            return o;
        });
        lenient().when(orders.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private Product sampleProduct() {
        Product p = new Product("BE-101");
        p.setName("Finolex Wire 1.5 sqmm");
        p.setBrand("Finolex");
        p.setCategory("Wires");
        p.setPrice(new BigDecimal("1850.00"));
        p.setMrp(new BigDecimal("2290.00"));
        p.setBulkPrice(new BigDecimal("1760.00"));
        p.setBulkMinQty(5);
        p.setStock(20);
        p.setActive(true);
        return p;
    }

    private Order sampleOrder(Long id, PaymentMethod method, PaymentStatus payStatus, OrderStatus status) {
        Order o = new Order();
        ReflectionTestUtils.setField(o, "id", id);
        o.setOrderRef("BE-ORD-AB23CD");
        o.setPublicToken("validSecretTokenValue1234");
        o.setBuyerName("Praveen");
        o.setBuyerPhone("8667460560");
        o.setBuyerAddress("Namakkal");
        o.setSellerGstin("33BIBPR8021G1ZH");
        o.setPaymentMethod(method);
        o.setPaymentStatus(payStatus);
        o.setStatus(status);
        o.setGstRate(new BigDecimal("18.00"));
        o.setSubtotal(new BigDecimal("1850.00"));
        o.setCouponDiscount(BigDecimal.ZERO);
        o.setTaxableValue(new BigDecimal("1567.80"));
        o.setCgst(new BigDecimal("141.10"));
        o.setSgst(new BigDecimal("141.10"));
        o.setIgst(BigDecimal.ZERO);
        o.setGrandTotal(new BigDecimal("1850.00"));
        o.setTotalSavings(new BigDecimal("440.00"));
        o.setFreeDelivery(false);
        o.addItem(new OrderItem(1, "BE-101", "Finolex Wire", "Finolex", 1,
                new BigDecimal("2290.00"), new BigDecimal("1850.00"), false, new BigDecimal("1850.00")));
        return o;
    }

    @Test
    void invoicePdfWithWrongOrMissingTokenThrowsNotFound() {
        Order o = sampleOrder(1L, PaymentMethod.UPI, PaymentStatus.PAID, OrderStatus.CONFIRMED);
        o.setInvoiceNumber("BE/26-27/0001");
        o.setInvoiceDate(LocalDate.of(2026, 12, 12));
        lenient().when(orders.findById(1L)).thenReturn(Optional.of(o));

        assertThrows(NotFoundException.class, () -> service.getCustomerInvoicePdf(1L, null));
        assertThrows(NotFoundException.class, () -> service.getCustomerInvoicePdf(1L, "wrong-token"));
    }

    @Test
    void invoicePdfWithValidTokenWhilePendingThrowsPaymentPending() {
        Order o = sampleOrder(1L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.PLACED);
        when(orders.findById(1L)).thenReturn(Optional.of(o));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.getCustomerInvoicePdf(1L, "validSecretTokenValue1234"));
        assertEquals("PAYMENT_PENDING", ex.getCode());
    }

    @Test
    void invoicePdfWithValidTokenAfterPaidReturnsPdfBytes() {
        Order o = sampleOrder(1L, PaymentMethod.UPI, PaymentStatus.PAID, OrderStatus.PLACED);
        o.setInvoiceNumber("BE/26-27/0001");
        o.setInvoiceDate(LocalDate.of(2026, 12, 12));
        when(orders.findById(1L)).thenReturn(Optional.of(o));

        byte[] pdf = service.getCustomerInvoicePdf(1L, "validSecretTokenValue1234");
        assertNotNull(pdf);
        assertTrue(pdf.length > 100);
        assertEquals("%PDF", new String(pdf, 0, 4));
    }

    @Test
    void reportPaymentWithDuplicateUtrThrowsUtrUsedAndSameOrderIsIdempotent() {
        Order o2 = sampleOrder(2L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.PLACED);
        when(orders.findById(2L)).thenReturn(Optional.of(o2));
        when(orders.existsByUpiReferenceAndIdNot("412345678901", 2L)).thenReturn(true);

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.reportPayment(2L, "validSecretTokenValue1234",
                        new ReportPaymentRequest("412345678901")));
        assertEquals("UTR_USED", ex.getCode());

        // Same UTR repeated on same order is idempotent
        o2.setUpiReference("499999999999");
        o2.setPaymentReportedAt(clock.instant());
        OrderPaymentStatusResponse res = service.reportPayment(2L, "validSecretTokenValue1234",
                new ReportPaymentRequest("499999999999"));
        assertEquals("499999999999", res.upiReference());
    }

    @Test
    void markPaidWithWrongReceivedAmountThrowsAmountMismatch() {
        Order o = sampleOrder(1L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.PLACED);
        when(orders.findById(1L)).thenReturn(Optional.of(o));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.update(1L,
                        new OrderUpdateRequest(null, PaymentStatus.PAID, null, new BigDecimal("1800.00"), null),
                        "manager"));
        assertEquals("AMOUNT_MISMATCH", ex.getCode());
    }

    @Test
    void confirmOnUnpaidUpiOrderThrowsPaymentNotVerified() {
        Order o = sampleOrder(1L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.PLACED);
        when(orders.findById(1L)).thenReturn(Optional.of(o));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.update(1L,
                        new OrderUpdateRequest(OrderStatus.CONFIRMED, null, null, null, null),
                        "manager"));
        assertEquals("PAYMENT_NOT_VERIFIED", ex.getCode());
    }

    @Test
    void thirdOpenUnpaidOrderForSamePhoneThrowsTooManyOpenOrders() {
        when(orders.countByBuyerPhoneAndStatusAndPaymentStatus("8667460560", OrderStatus.PLACED, PaymentStatus.PENDING))
                .thenReturn(2L);

        OrderRequest req = new OrderRequest(
                new CustomerRequest("Praveen", "8667460560", "Namakkal", null),
                List.of(new OrderLineRequest("BE-101", 1)),
                null,
                null,
                null,
                true,
                null,
                PaymentMethod.UPI
        );

        ConflictException ex = assertThrows(ConflictException.class, () -> service.place(req));
        assertEquals("TOO_MANY_OPEN_ORDERS", ex.getCode());
    }

    @Test
    void invoiceNumberIsNullAfterPlaceAndAssignedOnMarkPaid() {
        Product p = sampleProduct();
        when(orders.countByBuyerPhoneAndStatusAndPaymentStatus("8667460560", OrderStatus.PLACED, PaymentStatus.PENDING))
                .thenReturn(0L);
        when(products.findAllById(any())).thenReturn(List.of(p));

        OrderRequest req = new OrderRequest(
                new CustomerRequest("Praveen", "8667460560", "Namakkal", null),
                List.of(new OrderLineRequest("BE-101", 1)),
                null,
                null,
                null,
                true,
                null,
                PaymentMethod.UPI
        );

        OrderResponse placed = service.place(req);
        assertNull(placed.invoiceNumber());
        assertNotNull(placed.orderRef());
        assertTrue(placed.orderRef().startsWith("BE-ORD-"));
        assertNotNull(placed.publicToken());

        // Now mark paid
        Order savedOrder = sampleOrder(1L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.PLACED);
        when(orders.findById(1L)).thenReturn(Optional.of(savedOrder));
        when(invoiceNumbers.next(LocalDate.of(2026, 12, 12))).thenReturn("BE/26-27/0001");

        OrderResponse paid = service.update(1L,
                new OrderUpdateRequest(null, PaymentStatus.PAID, null, new BigDecimal("1850.00"), null),
                "manager");
        assertEquals("BE/26-27/0001", paid.invoiceNumber());
        assertEquals(PaymentStatus.PAID, paid.paymentStatus());
        assertEquals("manager", paid.paidBy());
        assertEquals(new BigDecimal("1850.00"), paid.paidAmount());
    }

    @Test
    void cashOrderConfirmsWithoutPaidAndAssignsInvoiceNumber() {
        Order cash = sampleOrder(5L, PaymentMethod.CASH_AT_STORE, PaymentStatus.PENDING, OrderStatus.PLACED);
        when(orders.findById(5L)).thenReturn(Optional.of(cash));
        when(invoiceNumbers.next(LocalDate.of(2026, 12, 12))).thenReturn("BE/26-27/0002");
        when(products.decrementStock(eq("BE-101"), eq(1), any())).thenReturn(1);

        OrderResponse confirmed = service.update(5L,
                new OrderUpdateRequest(OrderStatus.CONFIRMED, null, null, null, null),
                "manager");
        assertEquals(OrderStatus.CONFIRMED, confirmed.status());
        assertEquals("BE/26-27/0002", confirmed.invoiceNumber());
        verify(products).decrementStock(eq("BE-101"), eq(1), any());
    }

    @Test
    void cancellingPaidOrderMovesToRefundPendingAndRestocksConfirmedOrder() {
        Order paid = sampleOrder(6L, PaymentMethod.UPI, PaymentStatus.PAID, OrderStatus.CONFIRMED);
        paid.setInvoiceNumber("BE/26-27/0003");
        paid.setInvoiceDate(LocalDate.of(2026, 12, 12));
        when(orders.findById(6L)).thenReturn(Optional.of(paid));

        OrderResponse cancelled = service.update(6L,
                new OrderUpdateRequest(OrderStatus.CANCELLED, null, null, null, null),
                "manager");
        assertEquals(OrderStatus.CANCELLED, cancelled.status());
        assertEquals(PaymentStatus.REFUND_PENDING, cancelled.paymentStatus());
        assertEquals("BE/26-27/0003", cancelled.invoiceNumber());
        verify(products).incrementStock(eq("BE-101"), eq(1), any());

        OrderResponse refunded = service.update(6L,
                new OrderUpdateRequest(null, PaymentStatus.REFUNDED, null, null, "REF-998877"),
                "manager");
        assertEquals(PaymentStatus.REFUNDED, refunded.paymentStatus());
        assertEquals("REF-998877", refunded.refundReference());
        assertEquals("manager", refunded.refundedBy());
        verify(eventPublisher).publishEvent(any(OrderRefundedEvent.class));
    }

    @Test
    void customerCanCancelPendingPlacedOrderWithValidTokenButNotPaidOrder() {
        Order pending = sampleOrder(7L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.PLACED);
        when(orders.findById(7L)).thenReturn(Optional.of(pending));

        OrderResponse cancelled = service.cancelByCustomer(7L, "validSecretTokenValue1234");
        assertEquals(OrderStatus.CANCELLED, cancelled.status());

        Order paid = sampleOrder(8L, PaymentMethod.UPI, PaymentStatus.PAID, OrderStatus.CONFIRMED);
        when(orders.findById(8L)).thenReturn(Optional.of(paid));
        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.cancelByCustomer(8L, "validSecretTokenValue1234"));
        assertEquals("CANNOT_CANCEL", ex.getCode());
    }

    @Test
    void cancelWithPaymentReportedSetThrowsPaymentReported() {
        Order reported = sampleOrder(9L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.PLACED);
        reported.setUpiReference("412345678901");
        reported.setPaymentReportedAt(clock.instant());
        when(orders.findById(9L)).thenReturn(Optional.of(reported));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.cancelByCustomer(9L, "validSecretTokenValue1234"));
        assertEquals("PAYMENT_REPORTED", ex.getCode());
    }

    @Test
    void cancelWithWrongTokenThrowsNotFound() {
        Order pending = sampleOrder(10L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.PLACED);
        when(orders.findById(10L)).thenReturn(Optional.of(pending));

        assertThrows(NotFoundException.class, () -> service.cancelByCustomer(10L, "wrong-token"));
        assertThrows(NotFoundException.class, () -> service.cancelByCustomer(10L, null));
    }

    @Test
    void cancellingSameOrderTwiceIsIdempotent() {
        Order pending = sampleOrder(11L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.PLACED);
        when(orders.findById(11L)).thenReturn(Optional.of(pending));

        OrderResponse first = service.cancelByCustomer(11L, "validSecretTokenValue1234");
        assertEquals(OrderStatus.CANCELLED, first.status());

        OrderResponse second = service.cancelByCustomer(11L, "validSecretTokenValue1234");
        assertEquals(OrderStatus.CANCELLED, second.status());
    }

    @Test
    void markPaidOnCancelledOrderMovesToRefundPendingWithoutInvoiceNumber() {
        Order cancelled = sampleOrder(12L, PaymentMethod.UPI, PaymentStatus.PENDING, OrderStatus.CANCELLED);
        when(orders.findById(12L)).thenReturn(Optional.of(cancelled));

        OrderResponse res = service.update(12L,
                new OrderUpdateRequest(null, PaymentStatus.PAID, null, new BigDecimal("1850.00"), null),
                "manager");

        assertEquals(OrderStatus.CANCELLED, res.status());
        assertEquals(PaymentStatus.REFUND_PENDING, res.paymentStatus());
        assertNull(res.invoiceNumber());
        assertNull(res.invoiceDate());
        assertEquals(new BigDecimal("1850.00"), res.paidAmount());
        assertEquals("manager", res.paidBy());
        assertNotNull(res.paidAt());
    }
}
