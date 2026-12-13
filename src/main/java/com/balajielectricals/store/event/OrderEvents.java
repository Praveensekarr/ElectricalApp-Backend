package com.balajielectricals.store.event;

import com.balajielectricals.store.domain.ElectricianBooking;
import com.balajielectricals.store.domain.Order;

public class OrderEvents {

    public record OrderPlacedEvent(Order order) {}

    public record OrderConfirmedEvent(Order order) {}

    public record OrderDeliveredEvent(Order order) {}

    public record OrderCancelledEvent(Order order) {}

    public record PaymentReportedEvent(Order order) {}

    public record OrderPaidEvent(Order order) {}

    public record OrderRefundedEvent(Order order) {}

    public record BookingCreatedEvent(ElectricianBooking booking) {}
}

