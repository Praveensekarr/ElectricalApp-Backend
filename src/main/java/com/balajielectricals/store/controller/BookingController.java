package com.balajielectricals.store.controller;

import com.balajielectricals.store.dto.BookingRequest;
import com.balajielectricals.store.dto.BookingResponse;
import com.balajielectricals.store.dto.PageResponse;
import com.balajielectricals.store.service.ElectricianBookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class BookingController {

    private final ElectricianBookingService bookingService;

    public BookingController(ElectricianBookingService bookingService) {
        this.bookingService = bookingService;
    }

    /** Public customer booking creation */
    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse createBooking(@Valid @RequestBody BookingRequest request) {
        return bookingService.createBooking(request);
    }

    /** Admin: list bookings */
    @GetMapping("/admin/bookings")
    public PageResponse<BookingResponse> listBookings(@RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return bookingService.listBookings(page, size);
    }

    /** Admin: update booking status (ASSIGNED, COMPLETED, CANCELLED) */
    @PatchMapping("/admin/bookings/{id}")
    public BookingResponse updateStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
        String status = body.getOrDefault("status", "PENDING");
        return bookingService.updateStatus(id, status);
    }
}

