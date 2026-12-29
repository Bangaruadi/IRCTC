package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Unified payment response. Includes orderId + gatewayUrl + status + expiresAt
 * so it maps 1-to-1 to booking-service's PaymentInitiateResponse
 * as well as direct API clients.
 */
public record PaymentResponse(

        String paymentId,

        String orderId,

        String bookingId,

        String userId,

        BigDecimal amount,

        BigDecimal convenienceFee,

        BigDecimal totalAmount,

        String currency,

        PaymentMethod paymentMethod,

        PaymentProvider provider,

        String providerOrderId,

        String providerPaymentId,

        String gatewayUrl,

        String upiDeepLink,

        PaymentStatus status,

        String failureReason,

        Instant expiresAt,

        Instant paidAt,

        Instant createdAt

) {
}