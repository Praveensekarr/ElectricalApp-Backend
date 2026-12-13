package com.balajielectricals.store.service;

import com.balajielectricals.store.domain.ElectricianBooking;
import com.balajielectricals.store.domain.Order;

public interface WhatsAppNotificationService {

    /** Sends order acknowledgment to customer upon checkout */
    void notifyOrderPlacedCustomer(Order order);

    /** Sends new order alert to store manager/desk upon checkout */
    void notifyOrderPlacedStoreAlert(Order order);

    /** Sends official invoice message + attached PDF invoice + ETA to customer upon admin confirmation */
    void notifyOrderConfirmedCustomer(Order order, byte[] invoicePdf);

    /** Sends delivery completion confirmation to customer */
    void notifyOrderDeliveredCustomer(Order order);

    /** Sends cancellation alert to customer */
    void notifyOrderCancelledCustomer(Order order);

    /** Sends alert to store desk when customer reports completing UPI payment */
    void notifyPaymentReportedStoreAlert(Order order);

    /** Sends payment receipt confirmation to customer when admin marks order PAID */
    void notifyOrderPaidCustomer(Order order);

    /** Sends refund confirmation + UTR reference to customer when admin marks order REFUNDED */
    void notifyOrderRefundedCustomer(Order order);

    /** Sends electrician service booking confirmation to customer */
    void notifyBookingCustomer(ElectricianBooking booking);

    /** Sends electrician service dispatch alert to store desk */
    void notifyBookingStoreAlert(ElectricianBooking booking);
}

