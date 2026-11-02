package com.balajielectricals.store.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Decides whether the shop is open, evaluated on the server in Indian Standard Time so a customer with a wrong
 * phone clock (or a different time zone) still sees the truth.
 *
 * <ul>
 *   <li>Monday-Saturday: 09:00 - 21:00</li>
 *   <li>Sunday: 09:00 - 13:30</li>
 * </ul>
 * The opening minute is inclusive, the closing minute exclusive (21:00:00 is already "closed").
 */
public class StoreHoursService {

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static final LocalTime OPENING = LocalTime.of(9, 0);
    private static final LocalTime CLOSING_MON_SAT = LocalTime.of(21, 0);
    private static final LocalTime CLOSING_SUNDAY = LocalTime.of(13, 30);

    /**
     * @param open           whether the store is open at {@code nowIst}
     * @param nowIst         the instant evaluated, in IST
     * @param opensAt        today's opening time
     * @param closesAt       today's closing time
     * @param nextChangeAt   when the status next flips (closing time if open, otherwise the next opening)
     */
    public record Status(boolean open, ZonedDateTime nowIst, LocalTime opensAt, LocalTime closesAt,
                         ZonedDateTime nextChangeAt) {
    }

    private final Clock clock;

    public StoreHoursService(Clock clock) {
        this.clock = clock;
    }

    public Status currentStatus() {
        return statusAt(clock.instant());
    }

    public boolean isOpen() {
        return currentStatus().open();
    }

    public Status statusAt(Instant instant) {
        ZonedDateTime now = instant.atZone(IST);
        LocalTime time = now.toLocalTime();
        LocalTime closing = closingTime(now.getDayOfWeek());

        boolean open = !time.isBefore(OPENING) && time.isBefore(closing);

        ZonedDateTime nextChange;
        if (open) {
            nextChange = now.toLocalDate().atTime(closing).atZone(IST);
        } else if (time.isBefore(OPENING)) {
            nextChange = now.toLocalDate().atTime(OPENING).atZone(IST);
        } else {
            LocalDate tomorrow = now.toLocalDate().plusDays(1);
            nextChange = tomorrow.atTime(OPENING).atZone(IST);
        }
        return new Status(open, now, OPENING, closing, nextChange);
    }

    static LocalTime closingTime(DayOfWeek day) {
        return day == DayOfWeek.SUNDAY ? CLOSING_SUNDAY : CLOSING_MON_SAT;
    }

    /** "9:00 AM" / "1:30 PM". Hand-rolled because JDK 20+ locale data puts a narrow no-break space before AM/PM. */
    public static String format12Hour(LocalTime time) {
        int hour = time.getHour() % 12 == 0 ? 12 : time.getHour() % 12;
        String suffix = time.getHour() < 12 ? "AM" : "PM";
        return hour + ":" + String.format("%02d", time.getMinute()) + " " + suffix;
    }
}
