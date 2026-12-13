package com.balajielectricals.store.controller;

import com.balajielectricals.store.config.AppProperties;
import com.balajielectricals.store.config.SecurityConfig;
import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentMethod;
import com.balajielectricals.store.domain.PaymentStatus;
import com.balajielectricals.store.dto.OrderResponse;
import com.balajielectricals.store.dto.PricingResponse;
import com.balajielectricals.store.exception.ConflictException;
import com.balajielectricals.store.exception.GlobalExceptionHandler;
import com.balajielectricals.store.exception.NotFoundException;
import com.balajielectricals.store.security.RestSecurityErrorHandler;
import com.balajielectricals.store.service.OrderService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class OrderPaymentMockMvcTest {

    @Mock private OrderService orderService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new OrderController(orderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    private static OrderResponse sampleResponse(String invoiceNumber, PaymentStatus payStatus) {
        return new OrderResponse(
                1L, "BE-ORD-AB23CD", "validTok", invoiceNumber,
                invoiceNumber != null ? LocalDate.of(2026, 12, 12) : null,
                OrderStatus.PLACED, PaymentMethod.UPI, payStatus,
                null, null, null,
                new OrderResponse.Seller("Balaji Electricals", "Namakkal", List.of("94421 90934"), "33BIBPR8021G1ZH"),
                new OrderResponse.Buyer("Praveen", "8667460560", "Namakkal", null),
                "Same-Day Site Delivery",
                new PricingResponse(List.of(), new BigDecimal("1850.00"), null, null, BigDecimal.ZERO,
                        new BigDecimal("1567.80"), new BigDecimal("18.00"), new BigDecimal("141.10"),
                        new BigDecimal("141.10"), BigDecimal.ZERO, new BigDecimal("1850.00"),
                        BigDecimal.ZERO, false, new BigDecimal("10000")),
                Instant.now(), true, null, null, "PENDING", null, null, null, null, null
        );
    }

    @Test
    void invoicePdfMissingOrWrongTokenReturns404() throws Exception {
        when(orderService.getCustomerInvoicePdf(1L, null)).thenThrow(new NotFoundException("Order 1 not found"));
        when(orderService.getCustomerInvoicePdf(1L, "wrong")).thenThrow(new NotFoundException("Order 1 not found"));

        mockMvc.perform(get("/api/orders/1/invoice-pdf"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/orders/1/invoice-pdf").param("t", "wrong"))
                .andExpect(status().isNotFound());
    }

    @Test
    void invoicePdfWhilePendingReturns409PaymentPending() throws Exception {
        when(orderService.getCustomerInvoicePdf(1L, "good"))
                .thenThrow(new ConflictException("PAYMENT_PENDING", "Invoice is available after payment is verified"));

        mockMvc.perform(get("/api/orders/1/invoice-pdf").param("t", "good"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_PENDING"));
    }

    @Test
    void invoicePdfAfterPaidReturns200ApplicationPdf() throws Exception {
        byte[] pdfBytes = "%PDF-1.4\n...".getBytes();
        when(orderService.getCustomerInvoicePdf(1L, "good")).thenReturn(pdfBytes);
        when(orderService.getForCustomer(1L, "good")).thenReturn(sampleResponse("BE/26-27/0001", PaymentStatus.PAID));

        mockMvc.perform(get("/api/orders/1/invoice-pdf").param("t", "good"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(pdfBytes));
    }

    @Test
    void reportPaymentWith11DigitUtrReturns400ValidationFailed() throws Exception {
        mockMvc.perform(post("/api/orders/1/report-payment")
                        .param("t", "good")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"upiReference\":\"12345678901\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void reportPaymentDuplicateUtrReturns409UtrUsed() throws Exception {
        when(orderService.reportPayment(eq(2L), eq("good"), any()))
                .thenThrow(new ConflictException("UTR_USED", "This UTR has already been used on another order"));

        mockMvc.perform(post("/api/orders/2/report-payment")
                        .param("t", "good")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"upiReference\":\"412345678901\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UTR_USED"));
    }

    @Test
    void thirdOpenOrderReturns409TooManyOpenOrders() throws Exception {
        when(orderService.place(any()))
                .thenThrow(new ConflictException("TOO_MANY_OPEN_ORDERS", "Too many open unpaid orders"));

        String payload = """
                {
                  "customer": {"name":"Praveen","phone":"8667460560","address":"Namakkal"},
                  "items": [{"productId":"BE-101","qty":1}],
                  "paymentMethod": "UPI"
                }
                """;
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TOO_MANY_OPEN_ORDERS"))
                .andExpect(jsonPath("$.publicToken").doesNotExist())
                .andExpect(jsonPath("$.orderRef").doesNotExist())
                .andExpect(jsonPath("$.orders").doesNotExist())
                .andExpect(content().string(not(containsString("validTok"))))
                .andExpect(content().string(not(containsString("BE-ORD-"))));
    }

    @Test
    void customerCancelEndpointCoversSuccessPaymentReportedAndWrongToken() throws Exception {
        OrderResponse cancelled = new OrderResponse(
                1L, "BE-ORD-AB23CD", "validTok", null, null,
                OrderStatus.CANCELLED, PaymentMethod.UPI, PaymentStatus.PENDING,
                null, null, null,
                new OrderResponse.Seller("Balaji Electricals", "Namakkal", List.of("94421 90934"), "33BIBPR8021G1ZH"),
                new OrderResponse.Buyer("Praveen", "8667460560", "Namakkal", null),
                "Same-Day Site Delivery",
                new PricingResponse(List.of(), new BigDecimal("1850.00"), null, null, BigDecimal.ZERO,
                        new BigDecimal("1567.80"), new BigDecimal("18.00"), new BigDecimal("141.10"),
                        new BigDecimal("141.10"), BigDecimal.ZERO, new BigDecimal("1850.00"),
                        BigDecimal.ZERO, false, new BigDecimal("10000")),
                Instant.now(), true, null, null, "PENDING", null, null, null, null, null
        );
        when(orderService.cancelByCustomer(1L, "validTok")).thenReturn(cancelled);
        when(orderService.cancelByCustomer(1L, "wrong")).thenThrow(new NotFoundException("Order 1 not found"));
        when(orderService.cancelByCustomer(2L, "validTok"))
                .thenThrow(new ConflictException("PAYMENT_REPORTED", "Payment already reported."));

        mockMvc.perform(post("/api/orders/1/cancel").param("t", "validTok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post("/api/orders/1/cancel").param("t", "wrong"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/orders/2/cancel").param("t", "validTok"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_REPORTED"));
    }

    @Test
    void adminEndpointIsRejectedWithoutAuthentication() throws Exception {
        AnnotationConfigWebApplicationContext wac = new AnnotationConfigWebApplicationContext();
        wac.setServletContext(new MockServletContext());
        wac.register(SecuritySliceConfig.class);
        wac.refresh();

        Filter securityFilterChain = wac.getBean("springSecurityFilterChain", Filter.class);
        MockMvc securedMvc = MockMvcBuilders.webAppContextSetup(wac)
                .addFilters(securityFilterChain)
                .build();

        securedMvc.perform(get("/api/admin/orders"))
                .andExpect(status().isUnauthorized());

        wac.close();
    }

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, RestSecurityErrorHandler.class, GlobalExceptionHandler.class})
    static class SecuritySliceConfig {
        @Bean
        OrderService orderService() {
            return mock(OrderService.class);
        }

        @Bean
        AdminOrderController adminOrderController(OrderService orderService) {
            return new AdminOrderController(orderService);
        }

        @Bean
        AppProperties appProperties() {
            return new AppProperties(
                    new AppProperties.Jwt("test-jwt-signing-secret-must-be-at-least-32-chars", "balaji-api", 480),
                    new AppProperties.Cors(List.of("http://localhost:5173")),
                    new AppProperties.Admin("manager", "strongpassword123"),
                    new AppProperties.RateLimit(10, 12),
                    new AppProperties.WhatsApp("mock", "", "", "v20.0", "919442190934", true),
                    new AppProperties.Orders(30, 1440),
                    "http://localhost:5173"
            );
        }
    }
}
