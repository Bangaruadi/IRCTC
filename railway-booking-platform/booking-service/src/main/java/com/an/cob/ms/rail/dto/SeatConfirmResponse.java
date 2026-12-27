package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Matches inventory-service POST /api/v1/inventory/confirm/{lockId} response 1-to-1.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SeatConfirmResponse(
        String lockId,
        String bookingId,
        String trainNo,
        LocalDate journeyDate,
        SeatStatus status,
        Instant confirmedAt,
        List<SeatLockResponse.LockedSeatDto> confirmedSeats
) {}