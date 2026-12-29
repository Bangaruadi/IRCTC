package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Emitted on payment-events topic when a payment succeeds.
 *
 * Contains the superset of fields consumed by booking-service
 * (transactionRef, userId, paidAt) and downstream analytics/notification
 * services (currency, provider, providerPaymentId).
 */
public record PaymentSuccessEvent(

        String paymentId,

        String bookingId,

        String userId,

        BigDecimal amount,

        String currency,

        String provider,

        String providerPaymentId,

        String transactionRef,

        Instant paidAt

) {
}