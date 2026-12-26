package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentFailedEvent(
        String paymentId,
        String bookingId,
        String lockId,
        String userId,
        String failureReason,
        Instant failedAt
) {}