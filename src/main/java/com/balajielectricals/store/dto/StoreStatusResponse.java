package com.balajielectricals.store.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * @param isOpen        the headline answer: {@code { "isOpen": true }}
 * @param serverTimeIst the instant that was evaluated, as an ISO-8601 string with the +05:30 offset
 * @param opensAt       today's opening time, e.g. "9:00 AM"
 * @param closesAt      today's closing time, e.g. "9:00 PM"
 * @param nextChangeAt  when the status next flips (ISO-8601, +05:30)
 * @param message       a ready-to-display line such as "Open now - closes at 9:00 PM"
 */
public record StoreStatusResponse(@JsonProperty("isOpen") boolean isOpen,
                                  String serverTimeIst,
                                  String opensAt,
                                  String closesAt,
                                  String nextChangeAt,
                                  String message) {
}
