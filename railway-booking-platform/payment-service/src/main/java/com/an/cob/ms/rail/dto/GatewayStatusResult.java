package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;

public record GatewayStatusResult(
        String providerOrderId,
        String providerPaymentId,
        PaymentStatus status,
        BigDecimal amount
) {}