package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Request sent to payment-service POST /api/v1/payments/initiate.
 */
public record PaymentInitiateRequest(
        String bookingId,
        String userId,
        BigDecimal amount,
        String currency,
        Instant expiresAt
) {}