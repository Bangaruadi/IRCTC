package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SeatLockExpiredEvent(
        String bookingId,
        String lockId,
        String userId,
        String reason,
        Instant expiredAt
) {}