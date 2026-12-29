package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentInitiatedEvent(

        String paymentId,

        String bookingId,

        String userId,

        BigDecimal amount,

        BigDecimal totalAmount,

        String currency,

        String provider,

        String providerOrderId,

        Instant initiatedAt

) {
}