package com.balajielectricals.store.controller;

import com.balajielectricals.store.dto.OrderPaymentStatusResponse;
import com.balajielectricals.store.dto.OrderRequest;
import com.balajielectricals.store.dto.OrderResponse;
import com.balajielectricals.store.dto.PricingResponse;
import com.balajielectricals.store.dto.QuoteRequest;
import com.balajielectricals.store.dto.ReportPaymentRequest;
import com.balajielectricals.store.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public checkout endpoints used by the storefront cart drawer and the "GST Bill" dialog. */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /** Prices a cart (bulk tiers, coupon, GST split) without saving it. */
    @PostMapping("/quote")
    public PricingResponse quote(@Valid @RequestBody QuoteRequest request) {
        return orderService.quote(request);
    }

    /** Saves the order and returns the order reference and private token (invoice number issued after payment). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse place(@Valid @RequestBody OrderRequest request) {
        return orderService.place(request);
    }

    /** Customer-facing order details (protected by private order token ?t=). */
    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable Long id,
                             @RequestParam(value = "t", required = false) String token) {
        return orderService.getForCustomer(id, token);
    }

    /** Live order & payment status used by the storefront QR modal (protected by ?t=). */
    @GetMapping("/{id}/payment-status")
    public OrderPaymentStatusResponse paymentStatus(@PathVariable Long id,
                                                    @RequestParam(value = "t", required = false) String token) {
        return orderService.getPaymentStatus(id, token);
    }

    /** Customer confirmation after scanning & paying via UPI QR (requires 12-digit UTR and ?t=). */
    @PostMapping("/{id}/report-payment")
    public OrderPaymentStatusResponse reportPayment(@PathVariable Long id,
                                                    @RequestParam(value = "t", required = false) String token,
                                                    @RequestBody @Valid ReportPaymentRequest request) {
        return orderService.reportPayment(id, token, request);
    }

    /** Customer self-cancellation for open unpaid orders (requires ?t=). */
    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@PathVariable Long id,
                                @RequestParam(value = "t", required = false) String token) {
        return orderService.cancelByCustomer(id, token);
    }

    /** Download official GST Tax Invoice as PDF (protected by ?t= and locked until PAID or CONFIRMED). */
    @GetMapping(value = "/{id}/invoice-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadInvoicePdf(@PathVariable Long id,
                                                     @RequestParam(value = "t", required = false) String token) {
        byte[] pdf = orderService.getCustomerInvoicePdf(id, token);
        OrderResponse order = orderService.getForCustomer(id, token);
        String docNum = order.invoiceNumber() != null ? order.invoiceNumber() : order.orderRef();
        String filename = "Invoice_" + docNum.replace("/", "_") + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(pdf);
    }
}
