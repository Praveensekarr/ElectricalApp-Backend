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

    /** Sends electrician service booking confirmation to customer */
    void notifyBookingCustomer(ElectricianBooking booking);

    /** Sends electrician service dispatch alert to store desk */
    void notifyBookingStoreAlert(ElectricianBooking booking);
}

