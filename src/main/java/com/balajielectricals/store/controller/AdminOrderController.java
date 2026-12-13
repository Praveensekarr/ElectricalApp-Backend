package com.balajielectricals.store.controller;

import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentStatus;
import com.balajielectricals.store.dto.OrderResponse;
import com.balajielectricals.store.dto.OrderSummaryResponse;
import com.balajielectricals.store.dto.OrderUpdateRequest;
import com.balajielectricals.store.dto.PageResponse;
import com.balajielectricals.store.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/orders")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /** Newest first. Filters: status = PLACED|CONFIRMED|DELIVERED|CANCELLED, paymentStatus = PENDING|PAID|REFUND_PENDING|REFUNDED. */
    @GetMapping
    public PageResponse<OrderSummaryResponse> list(@RequestParam(required = false) OrderStatus status,
                                                   @RequestParam(required = false) PaymentStatus paymentStatus,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return orderService.list(status, paymentStatus, page, size);
    }

    /** The full invoice record, ready to print. */
    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable Long id) {
        return orderService.get(id);
    }

    /** Confirm (deducts stock), deliver, cancel (returns stock), mark paid, or mark refunded. */
    @PatchMapping("/{id}")
    public OrderResponse update(@PathVariable Long id,
                                @Valid @RequestBody OrderUpdateRequest request,
                                Authentication authentication) {
        String adminUsername = authentication != null ? authentication.getName() : "admin";
        return orderService.update(id, request, adminUsername);
    }

    /** Manually re-trigger WhatsApp order notification / invoice dispatch */
    @PostMapping("/{id}/resend-whatsapp")
    public OrderResponse resendWhatsApp(@PathVariable Long id) {
        return orderService.resendWhatsApp(id);
    }

    /** Download official GST Tax Invoice as PDF (returns 409 PAYMENT_PENDING if no invoice number yet). */
    @GetMapping(value = "/{id}/invoice-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadInvoicePdf(@PathVariable Long id) {
        byte[] pdf = orderService.getInvoicePdf(id);
        OrderResponse order = orderService.get(id);
        String docNum = order.invoiceNumber() != null ? order.invoiceNumber() : order.orderRef();
        String filename = "Invoice_" + docNum.replace("/", "_") + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(pdf);
    }
}
