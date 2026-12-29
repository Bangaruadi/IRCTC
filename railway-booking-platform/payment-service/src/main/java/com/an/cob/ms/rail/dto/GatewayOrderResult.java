package com.an.cob.ms.rail.dto;

public record GatewayOrderResult(
        PaymentProvider provider,
        String providerOrderId,
        String gatewayUrl,
        String upiDeepLink
) {}