package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SimulatorCheckoutResponse(
        String paymentId,
        String orderId,
        String bookingId,
        String providerPaymentId,
        PaymentStatus status,
        BigDecimal totalAmount,
        String currency,
        String message,
        Instant processedAt
) {}