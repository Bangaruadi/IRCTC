package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.BookingStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookingStatusHistoryRepository extends JpaRepository<BookingStatusHistory, String> {
    List<BookingStatusHistory> findByBookingIdOrderByChangedAtAsc(String bookingId);
}