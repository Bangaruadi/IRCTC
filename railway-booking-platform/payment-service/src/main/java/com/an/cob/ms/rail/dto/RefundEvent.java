package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record RefundEvent(

        String refundId,

        String paymentId,

        String bookingId,

        String userId,

        BigDecimal amount,

        String currency,

        String provider,

        String providerRefundId,

        String paymentMethod,

        String estimatedSettlement,

        String reason,

        String status,

        Instant timestamp

) {
}