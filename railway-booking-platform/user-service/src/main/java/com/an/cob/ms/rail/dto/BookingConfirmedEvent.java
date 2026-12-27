package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@JsonIgnoreProperties(ignoreUnknown = true)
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
