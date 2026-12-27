package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record BookingConfirmedEvent(
        String bookingId,
        String userId,
        String pnr,
        String trainNo,
        LocalDate journeyDate,
        BigDecimal amount,
        List<String> allocatedSeats,
        Instant confirmedAt
) {}