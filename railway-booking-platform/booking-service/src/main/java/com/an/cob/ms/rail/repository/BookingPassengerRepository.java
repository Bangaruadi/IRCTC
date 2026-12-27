package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.BookingPassenger;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookingPassengerRepository extends JpaRepository<BookingPassenger, String> {
    List<BookingPassenger> findByBookingBookingId(String bookingId);
}