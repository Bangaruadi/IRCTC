package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Synced 1-to-1 with user-service's UserPaymentSummaryDto.
 */
public record UserPaymentSummaryDto(
        String userId,
        long successfulPayments,
        BigDecimal totalAmountPaid,
        String currency,
        Instant lastPaymentAt,
        boolean degraded
) {}