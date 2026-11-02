package com.balajielectricals.store.controller;

import com.balajielectricals.store.domain.OrderStatus;
import com.balajielectricals.store.domain.PaymentStatus;
import com.balajielectricals.store.dto.OrderResponse;
import com.balajielectricals.store.dto.OrderSummaryResponse;
import com.balajielectricals.store.dto.OrderUpdateRequest;
import com.balajielectricals.store.dto.PageResponse;
import com.balajielectricals.store.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    /** Newest first. Filters: status = PLACED|CONFIRMED|DELIVERED|CANCELLED, paymentStatus = PENDING|PAID. */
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

    /** Confirm (deducts stock), deliver, cancel (returns stock), and/or mark paid. */
    @PatchMapping("/{id}")
    public OrderResponse update(@PathVariable Long id, @Valid @RequestBody OrderUpdateRequest request) {
        return orderService.update(id, request);
    }
}
