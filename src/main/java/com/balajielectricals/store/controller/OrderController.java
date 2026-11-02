package com.balajielectricals.store.controller;

import com.balajielectricals.store.dto.OrderRequest;
import com.balajielectricals.store.dto.OrderResponse;
import com.balajielectricals.store.dto.PricingResponse;
import com.balajielectricals.store.dto.QuoteRequest;
import com.balajielectricals.store.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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
}
