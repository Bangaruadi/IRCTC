package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record BookingInitiatedEvent(
        String bookingId,
        String userId,
        String lockId,
        String trainNo,
        LocalDate journeyDate,
        BigDecimal amount,
        Instant expiresAt
) {}