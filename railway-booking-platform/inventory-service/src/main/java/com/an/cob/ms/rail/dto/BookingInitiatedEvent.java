package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.time.LocalDate;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingInitiatedEvent(
        String bookingId,
        String userId,
        String lockId,
        String trainNo,
        LocalDate journeyDate,
        Instant expiresAt
) {}