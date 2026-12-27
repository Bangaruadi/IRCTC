package com.an.cob.ms.rail.dto;

import java.time.Instant;

public record BookingFailedEvent(
        String bookingId,
        String userId,
        String lockId,
        String trainNo,
        BookingStatus status,
        String reason,
        Instant failedAt
) {}