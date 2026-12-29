package com.an.cob.ms.rail.gateway;

import com.an.cob.ms.rail.dto.GatewayOrderResult;
import com.an.cob.ms.rail.dto.GatewayRefundResult;
import com.an.cob.ms.rail.dto.GatewayStatusResult;
import com.an.cob.ms.rail.dto.PaymentProvider;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Pluggable Strategy interface for external payment gateways.
 * Swap Simulated* providers with real Razorpay/PayU/CCavenue HTTP SDK adapters
 * without touching PaymentService or downstream booking/inventory services.
 */
public interface PaymentGatewayProvider {

    PaymentProvider providerType();

    GatewayOrderResult createOrder(String bookingId, BigDecimal totalAmount, String currency, Instant expiresAt);

    boolean verifyWebhookSignature(String rawPayload, String signatureHeader);

    GatewayStatusResult fetchOrderStatus(String providerOrderId, BigDecimal expectedAmount);

    GatewayRefundResult initiateRefund(String providerPaymentId, BigDecimal amount, String reason);
}