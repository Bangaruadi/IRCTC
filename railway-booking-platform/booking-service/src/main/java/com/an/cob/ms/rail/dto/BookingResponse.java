package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record BookingResponse(
        String bookingId,
        String userId,
        String trainNo,
        LocalDate journeyDate,
        String fromStation,
        String toStation,
        TravelClass classCode,
        QuotaType quota,
        String lockId,
        BookingStatus status,
        BigDecimal amount,
        String pnr,
        String paymentId,
        String paymentGatewayUrl,
        String paymentStatus,
        Instant expiresAt,
        Instant createdAt,
        List<BookingPassengerDto> passengers
) {}