package com.balajielectricals.store.controller;

import com.balajielectricals.store.dto.StoreStatusResponse;
import com.balajielectricals.store.service.StoreHoursService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.format.DateTimeFormatter;

@RestController
@RequestMapping("/api/store")
public class StoreController {

    private final StoreHoursService hours;

    public StoreController(StoreHoursService hours) {
        this.hours = hours;
    }

    /** {@code GET /api/store/status} -> {@code { "isOpen": true, ... }}, evaluated in IST on the server. */
    @GetMapping("/status")
    public ResponseEntity<StoreStatusResponse> status() {
        StoreHoursService.Status s = hours.currentStatus();
        String opens = StoreHoursService.format12Hour(s.opensAt());
        String closes = StoreHoursService.format12Hour(s.closesAt());

        String message;
        if (s.open()) {
            message = "Open now • closes at " + closes;
        } else {
            boolean today = s.nextChangeAt().toLocalDate().equals(s.nowIst().toLocalDate());
            message = "Closed • opens " + (today ? "today" : "tomorrow") + " at " + opens;
        }

        StoreStatusResponse body = new StoreStatusResponse(
                s.open(),
                s.nowIst().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                opens,
                closes,
                s.nextChangeAt().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                message);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
