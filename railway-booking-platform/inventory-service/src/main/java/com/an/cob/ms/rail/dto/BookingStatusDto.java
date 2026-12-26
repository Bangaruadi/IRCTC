package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Matches booking-service GET /api/v1/bookings/{bookingId} response.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingStatusDto(
        String bookingId,
        String userId,
        String status,
        String trainNo
) {}