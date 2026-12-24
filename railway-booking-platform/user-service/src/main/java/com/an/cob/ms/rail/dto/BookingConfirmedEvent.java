package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record BookingConfirmedEvent(
        String bookingId,
        String userId,
        String pnr,
        String trainNo,
        LocalDate journeyDate,
        BigDecimal amount,
        Instant confirmedAt
) {
}
