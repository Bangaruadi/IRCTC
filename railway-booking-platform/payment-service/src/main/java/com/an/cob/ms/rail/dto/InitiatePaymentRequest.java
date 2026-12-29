package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Payment initiation request accepted by POST /api/v1/payments/initiate.
 * Compatible with both direct client requests and booking-service's PaymentClient.
 *
 * NOTE: Any client-supplied amount is NEVER trusted; payment-service always fetches
 * the authoritative fare amount from booking-service via Feign.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InitiatePaymentRequest(

        @NotBlank(message = "bookingId is required")
        String bookingId,

        PaymentMethod paymentMethod,

        String currency,

        String userId,

        BigDecimal amount,

        Instant expiresAt

) {
}