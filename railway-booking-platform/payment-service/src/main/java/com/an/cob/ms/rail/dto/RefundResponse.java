package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record RefundResponse(

        String refundId,

        String paymentId,

        String bookingId,

        BigDecimal amount,

        String currency,

        PaymentMethod paymentMethod,

        PaymentProvider provider,

        String providerRefundId,

        String reason,

        RefundStatus status,

        String estimatedSettlement,

        Instant initiatedAt,

        Instant completedAt

) {
}