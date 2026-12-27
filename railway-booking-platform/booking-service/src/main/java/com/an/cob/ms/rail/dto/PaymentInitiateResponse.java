package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

/**
 * Response from payment-service POST /api/v1/payments/initiate.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentInitiateResponse(
        String paymentId,
        String orderId,
        String bookingId,
        String gatewayUrl,
        String status,
        Instant expiresAt
) {}