package com.balajielectricals.store.controller;

import com.balajielectricals.store.dto.OrderRequest;
import com.balajielectricals.store.dto.OrderResponse;
import com.balajielectricals.store.dto.PricingResponse;
import com.balajielectricals.store.dto.QuoteRequest;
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

    /** Saves the order and returns the issued tax invoice (invoice number, line items, CGST/SGST, grand total). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse place(@Valid @RequestBody OrderRequest request) {
        return orderService.place(request);
    }

    /** Download official GST Tax Invoice as PDF */
    @GetMapping(value = "/{id}/invoice-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadInvoicePdf(@PathVariable Long id) {
        byte[] pdf = orderService.getInvoicePdf(id);
        OrderResponse order = orderService.get(id);
        String filename = "Invoice_" + order.invoiceNumber().replace("/", "_") + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(pdf);
    }
}
