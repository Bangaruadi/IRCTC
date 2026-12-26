package com.an.cob.ms.rail.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record SeatReleasedEvent(
        String lockId,
        String bookingId,
        String trainNo,
        LocalDate journeyDate,
        TravelClass travelClass,
        QuotaType quota,
        List<String> releasedSeats,
        String reason,
        Instant occurredAt
) {}