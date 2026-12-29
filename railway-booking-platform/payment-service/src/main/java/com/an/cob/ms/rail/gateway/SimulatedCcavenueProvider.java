package com.an.cob.ms.rail.gateway;

import com.an.cob.ms.rail.config.PaymentProperties;
import com.an.cob.ms.rail.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class SimulatedCcavenueProvider implements PaymentGatewayProvider {

    private final PaymentProperties properties;
    private final HmacSignatureService hmacSignatureService;

    @Override
    public PaymentProvider providerType() {
        return PaymentProvider.CCAVENUE;
    }

    @Override
    public GatewayOrderResult createOrder(String bookingId, BigDecimal totalAmount, String currency, Instant expiresAt) {
        String orderId = "order_ccav_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        String token = hmacSignatureService.generateCheckoutToken(orderId, expiresAt);
        String gatewayUrl = properties.getPublicGatewayBaseUrl()
                + "/api/v1/payments/checkout/" + orderId
                + "?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
        String upiDeepLink = String.format(
                "upi://pay?pa=irctc.ccav@sbi&pn=IRCTC%%20RailPay&tn=Booking%%20%s&am=%s&cu=%s",
                orderId, bookingId, totalAmount.toPlainString(), currency
        );
        return new GatewayOrderResult(PaymentProvider.CCAVENUE, orderId, gatewayUrl, upiDeepLink);
    }

    @Override
    public boolean verifyWebhookSignature(String rawPayload, String signatureHeader) {
        return hmacSignatureService.verifyWebhookSignature(PaymentProvider.CCAVENUE, rawPayload, signatureHeader);
    }

    @Override
    public GatewayStatusResult fetchOrderStatus(String providerOrderId, BigDecimal expectedAmount) {
        return new GatewayStatusResult(providerOrderId, null, PaymentStatus.FAILED, expectedAmount);
    }

    @Override
    public GatewayRefundResult initiateRefund(String providerPaymentId, BigDecimal amount, String reason) {
        String refundId = "rfnd_ccav_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        return new GatewayRefundResult(PaymentProvider.CCAVENUE, refundId, RefundStatus.COMPLETED);
    }
}