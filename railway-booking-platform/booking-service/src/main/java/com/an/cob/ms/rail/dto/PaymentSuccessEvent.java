package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentSuccessEvent(
        String paymentId,
        String bookingId,
        String userId,
        BigDecimal amount,
        String transactionRef,
        Instant paidAt
) {}