package com.balajielectricals.store.domain;

/**
 * PLACED    - received from the website, stock not yet reserved (the shop confirms by phone / WhatsApp)
 * CONFIRMED - accepted by the shop; stock has been deducted
 * DELIVERED - handed over
 * CANCELLED - abandoned; stock is returned if it had been deducted
 */
public enum OrderStatus {
    PLACED, CONFIRMED, DELIVERED, CANCELLED;

    public boolean canTransitionTo(OrderStatus target) {
        return switch (this) {
            case PLACED -> target == CONFIRMED || target == CANCELLED;
            case CONFIRMED -> target == DELIVERED || target == CANCELLED;
            case DELIVERED, CANCELLED -> false;
        };
    }
}
