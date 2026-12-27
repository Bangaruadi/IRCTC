package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Response for GET /api/v1/bookings/{bookingId}/payment-status polling endpoint.
 */
public record PaymentStatusResponse(
        String bookingId,
        BookingStatus bookingStatus,
        String paymentId,
        String paymentStatus,
        String paymentGatewayUrl,
        BigDecimal amount,
        String pnr,
        Instant expiresAt,
        long remainingSeconds
) {}