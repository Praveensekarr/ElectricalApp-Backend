package com.balajielectricals.store.service;

import com.balajielectricals.store.domain.ElectricianBooking;
import com.balajielectricals.store.dto.BookingRequest;
import com.balajielectricals.store.dto.BookingResponse;
import com.balajielectricals.store.dto.PageResponse;
import com.balajielectricals.store.event.OrderEvents.BookingCreatedEvent;
import com.balajielectricals.store.exception.NotFoundException;
import com.balajielectricals.store.repository.ElectricianBookingRepository;
import com.balajielectricals.store.util.PhoneNumbers;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ElectricianBookingService {

    private final ElectricianBookingRepository bookingRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ElectricianBookingService(ElectricianBookingRepository bookingRepository,
                                     ApplicationEventPublisher eventPublisher) {
        this.bookingRepository = bookingRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public BookingResponse createBooking(BookingRequest req) {
        ElectricianBooking booking = new ElectricianBooking();
        long seq = bookingRepository.nextBookingSequenceValue();
        booking.setBookingRef("BE-SRV-" + seq);
        booking.setCustomerName(req.customerName().trim());
        booking.setCustomerPhone(PhoneNumbers.normalizeIndianMobile(req.customerPhone()));
        booking.setCustomerAddress(req.customerAddress().trim());
        booking.setServiceId(req.serviceId().trim());
        booking.setServiceTitle(req.serviceTitle().trim());
        booking.setPreferredTime(req.preferredTime().trim());
        booking.setNotes(req.notes() != null ? req.notes().trim() : null);
        booking.setStatus("PENDING");
        booking.setWhatsappStatus("PENDING");

        ElectricianBooking saved = bookingRepository.save(booking);
        eventPublisher.publishEvent(new BookingCreatedEvent(saved));

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> listBookings(int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50));
        Page<ElectricianBooking> result = bookingRepository.findAllByOrderByCreatedAtDesc(pageable);
        return PageResponse.of(result, this::toResponse);
    }

    @Transactional
    public BookingResponse updateStatus(Long id, String status) {
        ElectricianBooking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Booking " + id + " not found"));
        booking.setStatus(status);
        return toResponse(bookingRepository.save(booking));
    }

    private BookingResponse toResponse(ElectricianBooking b) {
        return new BookingResponse(
                b.getId(),
                b.getBookingRef(),
                b.getCustomerName(),
                b.getCustomerPhone(),
                b.getCustomerAddress(),
                b.getServiceId(),
                b.getServiceTitle(),
                b.getPreferredTime(),
                b.getNotes(),
                b.getStatus(),
                b.getWhatsappStatus(),
                b.getCreatedAt()
        );
    }
}

