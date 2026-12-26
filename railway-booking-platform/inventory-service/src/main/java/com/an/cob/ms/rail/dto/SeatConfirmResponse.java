package com.an.cob.ms.rail.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record SeatConfirmResponse(
        String lockId,
        String bookingId,
        String trainNo,
        LocalDate journeyDate,
        SeatStatus status,
        Instant confirmedAt,
        List<SeatLockResponse.LockedSeatDto> confirmedSeats
) {}