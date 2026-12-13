package com.balajielectricals.store.service;

import com.balajielectricals.store.domain.ElectricianBooking;
import com.balajielectricals.store.domain.Order;
import com.balajielectricals.store.event.OrderEvents.BookingCreatedEvent;
import com.balajielectricals.store.event.OrderEvents.OrderCancelledEvent;
import com.balajielectricals.store.event.OrderEvents.OrderConfirmedEvent;
import com.balajielectricals.store.event.OrderEvents.OrderDeliveredEvent;
import com.balajielectricals.store.event.OrderEvents.OrderPaidEvent;
import com.balajielectricals.store.event.OrderEvents.OrderPlacedEvent;
import com.balajielectricals.store.event.OrderEvents.OrderRefundedEvent;
import com.balajielectricals.store.event.OrderEvents.PaymentReportedEvent;
import com.balajielectricals.store.repository.ElectricianBookingRepository;
import com.balajielectricals.store.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;

@Component
public class NotificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

    private final WhatsAppNotificationService whatsApp;
    private final InvoicePdfGenerator pdfGenerator;
    private final OrderRepository orderRepository;
    private final ElectricianBookingRepository bookingRepository;

    public NotificationEventListener(WhatsAppNotificationService whatsApp,
                                     InvoicePdfGenerator pdfGenerator,
                                     OrderRepository orderRepository,
                                     ElectricianBookingRepository bookingRepository) {
        this.whatsApp = whatsApp;
        this.pdfGenerator = pdfGenerator;
        this.orderRepository = orderRepository;
        this.bookingRepository = bookingRepository;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderPlaced(OrderPlacedEvent event) {
        Order order = orderRepository.findById(event.order().getId()).orElse(event.order());
        log.info("Processing asynchronous notifications for placed order {}", order.getOrderRef());
        try {
            whatsApp.notifyOrderPlacedCustomer(order);
            updateOrderStatus(order.getId(), "SENT", null);
        } catch (Exception e) {
            log.error("Failed to dispatch customer WhatsApp for placed order {}: {}", order.getOrderRef(), e.getMessage());
            updateOrderStatus(order.getId(), "FAILED", e.getMessage());
        }
        try {
            whatsApp.notifyOrderPlacedStoreAlert(order);
        } catch (Exception e) {
            log.warn("Failed to dispatch store-desk WhatsApp alert for order {}: {}", order.getOrderRef(), e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderConfirmed(OrderConfirmedEvent event) {
        Order order = orderRepository.findById(event.order().getId()).orElse(event.order());
        log.info("Processing asynchronous invoice PDF & WhatsApp dispatch for confirmed order #{}", order.getInvoiceNumber());
        try {
            byte[] pdf = pdfGenerator.generateInvoicePdf(order);
            whatsApp.notifyOrderConfirmedCustomer(order, pdf);
            updateOrderStatus(order.getId(), "SENT", null);
        } catch (Exception e) {
            log.error("Failed to dispatch WhatsApp invoice for confirmed order #{}: {}", order.getInvoiceNumber(), e.getMessage());
            updateOrderStatus(order.getId(), "FAILED", e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderDelivered(OrderDeliveredEvent event) {
        Order order = orderRepository.findById(event.order().getId()).orElse(event.order());
        log.info("Processing asynchronous delivery WhatsApp notification for order #{}", order.getInvoiceNumber());
        try {
            whatsApp.notifyOrderDeliveredCustomer(order);
            updateOrderStatus(order.getId(), "SENT", null);
        } catch (Exception e) {
            log.error("Failed to dispatch delivery WhatsApp for order #{}: {}", order.getInvoiceNumber(), e.getMessage());
            updateOrderStatus(order.getId(), "FAILED", e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderCancelled(OrderCancelledEvent event) {
        Order order = event.order();
        try {
            whatsApp.notifyOrderCancelledCustomer(order);
        } catch (Exception e) {
            log.error("Failed to dispatch cancellation WhatsApp for order #{}: {}", order.getInvoiceNumber(), e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPaymentReported(PaymentReportedEvent event) {
        Order order = orderRepository.findById(event.order().getId()).orElse(event.order());
        try {
            whatsApp.notifyPaymentReportedStoreAlert(order);
        } catch (Exception e) {
            log.warn("Failed to dispatch payment-reported alert for order #{}: {}", order.getInvoiceNumber(), e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderPaid(OrderPaidEvent event) {
        Order order = orderRepository.findById(event.order().getId()).orElse(event.order());
        try {
            whatsApp.notifyOrderPaidCustomer(order);
        } catch (Exception e) {
            log.warn("Failed to dispatch payment receipt WhatsApp for order #{}: {}", order.getInvoiceNumber(), e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onOrderRefunded(OrderRefundedEvent event) {
        Order order = orderRepository.findById(event.order().getId()).orElse(event.order());
        String ref = order.getInvoiceNumber() != null ? order.getInvoiceNumber() : order.getOrderRef();
        try {
            whatsApp.notifyOrderRefundedCustomer(order);
            updateOrderStatus(order.getId(), "SENT", null);
        } catch (Exception e) {
            log.warn("Failed to dispatch refund WhatsApp for order {}: {}", ref, e.getMessage());
            updateOrderStatus(order.getId(), "FAILED", e.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onBookingCreated(BookingCreatedEvent event) {
        ElectricianBooking booking = event.booking();
        log.info("Processing asynchronous notifications for electrician booking ref: {}", booking.getBookingRef());
        try {
            whatsApp.notifyBookingCustomer(booking);
            whatsApp.notifyBookingStoreAlert(booking);
            bookingRepository.findById(booking.getId()).ifPresent(b -> {
                b.setWhatsappStatus("SENT");
                b.setWhatsappSentAt(Instant.now());
                bookingRepository.save(b);
            });
        } catch (Exception e) {
            log.error("Failed to dispatch WhatsApp for booking {}: {}", booking.getBookingRef(), e.getMessage());
            bookingRepository.findById(booking.getId()).ifPresent(b -> {
                b.setWhatsappStatus("FAILED");
                bookingRepository.save(b);
            });
        }
    }

    private void updateOrderStatus(Long orderId, String status, String error) {
        try {
            orderRepository.findById(orderId).ifPresent(o -> {
                o.setWhatsappStatus(status);
                if ("SENT".equals(status)) {
                    o.setWhatsappSentAt(Instant.now());
                    o.setWhatsappError(null);
                } else {
                    o.setWhatsappError(error != null && error.length() > 500 ? error.substring(0, 500) : error);
                }
                orderRepository.save(o);
            });
        } catch (Exception ex) {
            log.warn("Could not update WhatsApp status on order {}: {}", orderId, ex.getMessage());
        }
    }
}

