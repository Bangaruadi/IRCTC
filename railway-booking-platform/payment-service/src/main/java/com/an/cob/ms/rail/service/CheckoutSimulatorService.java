package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.config.PaymentProperties;
import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.Payment;
import com.an.cob.ms.rail.exception.InvalidWebhookSignatureException;
import com.an.cob.ms.rail.gateway.HmacSignatureService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Realistic Payment Gateway Simulator Engine.
 * Evaluates deterministic Stripe/Razorpay-style magic test inputs (card numbers, UPI IDs, OTPs),
 * signs a genuine HMAC-SHA256 webhook payload, and dispatches it through PaymentService.processWebhook
 * so the full production webhook verification, deduplication, outbox, and Kafka pipeline executes end-to-end.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CheckoutSimulatorService {

    private final PaymentService paymentService;
    private final HmacSignatureService hmacSignatureService;
    private final PaymentProperties properties;
    private final ObjectMapper objectMapper;

    public SimulatorCheckoutResponse processSimulatedCheckout(SimulatorCheckoutRequest request) {
        if (!hmacSignatureService.verifyCheckoutToken(request.orderId(), request.token())) {
            throw new InvalidWebhookSignatureException("Invalid or expired checkout session token");
        }

        Payment payment = paymentService.getPaymentEntityByOrderId(request.orderId());
        simulateBankLatency();

        Outcome outcome = evaluateTestInputs(request);
        String providerPaymentId = "pay_" + payment.getProvider().name().toLowerCase() + "_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        WebhookPayloadDto webhookPayloadDto = new WebhookPayloadDto(
                "evt_sim_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14),
                outcome.success() ? "payment.captured" : "payment.failed",
                payment.getProviderOrderId(),
                providerPaymentId,
                outcome.success() ? "SUCCESS" : "FAILED",
                payment.getTotalAmount(),
                outcome.reasonCode(),
                outcome.message(),
                request.paymentMethod() != null ? request.paymentMethod() : payment.getPaymentMethod()
        );

        try {
            String rawJson = objectMapper.writeValueAsString(webhookPayloadDto);
            String hmacSignature = hmacSignatureService.signWebhookPayload(payment.getProvider(), rawJson);
            PaymentResponse updated = paymentService.processWebhook(payment.getProvider(), rawJson, hmacSignature);

            String userMessage = updated.status() == PaymentStatus.REFUNDED
                    ? "Payment received after 5-minute seat hold expired - automatic refund initiated"
                    : outcome.message();

            return new SimulatorCheckoutResponse(
                    updated.paymentId(),
                    updated.orderId(),
                    updated.bookingId(),
                    updated.providerPaymentId(),
                    updated.status(),
                    updated.totalAmount(),
                    updated.currency(),
                    userMessage,
                    Instant.now()
            );
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize simulated webhook payload", ex);
        }
    }

    private Outcome evaluateTestInputs(SimulatorCheckoutRequest req) {
        if (req.forceOutcome() != null && !req.forceOutcome().isBlank()) {
            return switch (req.forceOutcome().toUpperCase()) {
                case "INSUFFICIENT_FUNDS" -> new Outcome(false, "INSUFFICIENT_FUNDS", "Insufficient balance in account");
                case "BANK_DECLINED" -> new Outcome(false, "BANK_DECLINED", "Transaction declined by issuing bank");
                case "TIMEOUT" -> new Outcome(false, "GATEWAY_TIMEOUT", "Issuing bank did not respond in time");
                default -> new Outcome(true, null, "Payment authorized and captured successfully");
            };
        }

        PaymentMethod method = req.paymentMethod() != null ? req.paymentMethod() : PaymentMethod.UPI;

        if (method == PaymentMethod.UPI && req.upiId() != null) {
            String upi = req.upiId().trim().toLowerCase();
            if (upi.startsWith("fail") || upi.contains("decline")) {
                return new Outcome(false, "UPI_COLLECT_REJECTED", "UPI collect request rejected by payer");
            }
            return new Outcome(true, null, "UPI payment approved by NPCI switch");
        }

        if ((method == PaymentMethod.CREDIT_CARD || method == PaymentMethod.DEBIT_CARD) && req.cardNumber() != null) {
            String digits = req.cardNumber().replaceAll("\\D", "");
            if (digits.endsWith("0002")) {
                return new Outcome(false, "INSUFFICIENT_FUNDS", "Insufficient funds on card");
            }
            if (digits.endsWith("9999")) {
                return new Outcome(false, "BANK_DECLINED", "Card declined by issuing bank");
            }
            if (digits.endsWith("9998")) {
                return new Outcome(false, "GATEWAY_TIMEOUT", "Bank 3DS ACS timed out");
            }
            if (req.otp() == null || req.otp().isBlank() || !"123456".equals(req.otp().trim())) {
                return new Outcome(false, "INVALID_OTP", "3DS OTP verification failed (hint: use 123456)");
            }
            return new Outcome(true, null, "Card 3DS verified and payment captured");
        }

        return new Outcome(true, null, "Payment authorized and captured successfully");
    }

    private void simulateBankLatency() {
        long latencyMs = properties.getSimulatorLatencyMs();
        if (latencyMs <= 0) {
            return;
        }
        try {
            Thread.sleep(Math.min(latencyMs, 3000L));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private record Outcome(boolean success, String reasonCode, String message) {}
}