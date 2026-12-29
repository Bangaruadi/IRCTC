package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record WebhookPayloadDto(
        String eventId,
        String event,
        String orderId,
        String providerPaymentId,
        String status,
        BigDecimal amount,
        String reasonCode,
        String failureReason,
        PaymentMethod paymentMethod
) {}