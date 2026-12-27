package com.an.cob.ms.rail.dto;

import java.time.Instant;
import java.time.LocalDate;

public record SeatLockExpiredEvent(
        String bookingId,
        String userId,
        String lockId,
        String trainNo,
        LocalDate journeyDate,
        Instant expiredAt
) {}