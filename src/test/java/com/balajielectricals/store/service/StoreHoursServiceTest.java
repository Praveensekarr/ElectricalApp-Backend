package com.balajielectricals.store.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoreHoursServiceTest {

    private static StoreHoursService.Status at(String istIsoLocal) {
        // Input is an IST wall-clock time; convert to the UTC instant the server clock would report.
        Instant instant = java.time.LocalDateTime.parse(istIsoLocal)
                .atZone(StoreHoursService.IST).toInstant();
        return new StoreHoursService(Clock.fixed(instant, ZoneOffset.UTC)).currentStatus();
    }

    // 2026-11-02 is a Monday, 2026-11-07 a Saturday, 2026-11-08 a Sunday.

    @Test
    void closedJustBeforeOpening() {
        assertFalse(at("2026-11-02T08:59:59").open());
    }

    @Test
    void openAtNine() {
        assertTrue(at("2026-11-02T09:00:00").open());
    }

    @Test
    void weekdayOpenAtLastMinute() {
        assertTrue(at("2026-11-02T20:59:59").open());
    }

    @Test
    void weekdayClosedAtNinePm() {
        assertFalse(at("2026-11-02T21:00:00").open());
    }

    @Test
    void saturdayUsesWeekdayHours() {
        assertTrue(at("2026-11-07T20:30:00").open());
        assertFalse(at("2026-11-07T21:30:00").open());
    }

    @Test
    void sundayClosesEarly() {
        assertTrue(at("2026-11-08T13:29:59").open());
        assertFalse(at("2026-11-08T13:30:00").open());
        assertFalse(at("2026-11-08T18:00:00").open());
    }

    @Test
    void evaluatesInIstNotUtc() {
        // 2026-11-02 04:00 UTC == 09:30 IST (Monday) -> open
        Instant utc = Instant.parse("2026-11-02T04:00:00Z");
        assertTrue(new StoreHoursService(Clock.fixed(utc, ZoneOffset.UTC)).isOpen());
        // 2026-11-02 16:00 UTC == 21:30 IST -> closed, although 16:00 would look "open" if read as local UTC
        Instant lateUtc = Instant.parse("2026-11-02T16:00:00Z");
        assertFalse(new StoreHoursService(Clock.fixed(lateUtc, ZoneOffset.UTC)).isOpen());
    }

    @Test
    void sundayMidnightRolloverUsesIstDate() {
        // 2026-11-07 19:00 UTC == 2026-11-08 00:30 IST (Sunday) -> closed, next opening Sunday 09:00
        StoreHoursService.Status status = new StoreHoursService(
                Clock.fixed(Instant.parse("2026-11-07T19:00:00Z"), ZoneOffset.UTC)).currentStatus();
        assertFalse(status.open());
        assertEquals(LocalTime.of(13, 30), status.closesAt());
        assertEquals(8, status.nextChangeAt().getDayOfMonth());
        assertEquals(LocalTime.of(9, 0), status.nextChangeAt().toLocalTime());
    }

    @Test
    void nextChangeWhenClosedAfterHoursIsTomorrowMorning() {
        StoreHoursService.Status status = at("2026-11-02T22:00:00");
        assertFalse(status.open());
        assertEquals(3, status.nextChangeAt().getDayOfMonth());
        assertEquals(LocalTime.of(9, 0), status.nextChangeAt().toLocalTime());
    }

    @Test
    void nextChangeWhenOpenIsClosingTime() {
        StoreHoursService.Status status = at("2026-11-08T10:00:00");
        assertTrue(status.open());
        assertEquals(LocalTime.of(13, 30), status.nextChangeAt().toLocalTime());
    }

    @Test
    void formats12HourTimes() {
        assertEquals("9:00 AM", StoreHoursService.format12Hour(LocalTime.of(9, 0)));
        assertEquals("1:30 PM", StoreHoursService.format12Hour(LocalTime.of(13, 30)));
        assertEquals("9:00 PM", StoreHoursService.format12Hour(LocalTime.of(21, 0)));
        assertEquals("12:05 AM", StoreHoursService.format12Hour(LocalTime.of(0, 5)));
        assertEquals("12:00 PM", StoreHoursService.format12Hour(LocalTime.of(12, 0)));
    }
}
