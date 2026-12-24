package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record UserPaymentSummaryDto(
        String userId,
        long successfulPayments,
        BigDecimal totalAmountPaid,
        String currency,
        Instant lastPaymentAt,
        boolean degraded
) {
    public static UserPaymentSummaryDto unavailable(String userId) {
        return new UserPaymentSummaryDto(userId, 0, BigDecimal.ZERO, "INR", null, true);
    }
}
