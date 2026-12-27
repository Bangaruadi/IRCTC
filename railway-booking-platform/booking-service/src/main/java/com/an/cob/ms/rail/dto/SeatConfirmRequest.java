package com.an.cob.ms.rail.dto;

/**
 * Matches inventory-service POST /api/v1/inventory/confirm/{lockId} request 1-to-1.
 */
public record SeatConfirmRequest(
        String bookingId
) {}