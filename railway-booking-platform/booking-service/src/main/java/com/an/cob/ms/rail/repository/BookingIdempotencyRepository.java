package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.BookingIdempotency;
import com.an.cob.ms.rail.entity.BookingIdempotencyId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingIdempotencyRepository extends JpaRepository<BookingIdempotency, BookingIdempotencyId> {
}