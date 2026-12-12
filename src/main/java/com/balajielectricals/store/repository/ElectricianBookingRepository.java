package com.balajielectricals.store.repository;

import com.balajielectricals.store.domain.ElectricianBooking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface ElectricianBookingRepository extends JpaRepository<ElectricianBooking, Long> {

    Optional<ElectricianBooking> findByBookingRef(String bookingRef);

    Page<ElectricianBooking> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query(value = "select nextval('booking_ref_seq')", nativeQuery = true)
    long nextBookingSequenceValue();
}

