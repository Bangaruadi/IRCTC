package com.an.cob.ms.rail.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record SeatLockResponse(
        String lockId,
        String bookingId,
        String trainNo,
        LocalDate journeyDate,
        String fromStation,
        String toStation,
        TravelClass travelClass,
        QuotaType quota,
        long segmentMask,
        Instant lockExpiresAt,
        long ttlSeconds,
        List<LockedSeatDto> lockedSeats
) {
    public record LockedSeatDto(
            String coach,
            int seatNo,
            BerthType berthType,
            SeatStatus status
    ) {}
}