package com.an.cob.ms.rail.dto;

public record GatewayRefundResult(
        PaymentProvider provider,
        String providerRefundId,
        RefundStatus status
) {}