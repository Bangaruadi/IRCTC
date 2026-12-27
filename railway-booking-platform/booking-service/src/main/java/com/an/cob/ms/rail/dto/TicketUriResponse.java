package com.an.cob.ms.rail.dto;

import java.time.Instant;

/**
 * Response for GET /api/v1/bookings/{bookingId}/ticket (pre-signed S3 e-ticket PDF URL).
 */
public record TicketUriResponse(
        String bookingId,
        String pnr,
        String status,
        String s3Key,
        String presignedUrl,
        Instant expiresAt
) {}