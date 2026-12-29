package com.an.cob.ms.rail.gateway;

import com.an.cob.ms.rail.config.PaymentProperties;
import com.an.cob.ms.rail.dto.PaymentProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Cryptographic HMAC-SHA256 utility for:
 * 1. Verifying raw webhook payloads from Razorpay, PayU, and CCavenue (constant-time comparison).
 * 2. Verifying client-side checkout callback signatures (orderId|providerPaymentId).
 * 3. Issuing & validating short-lived signed checkout tokens for the hosted payment page.
 */
@Service
@RequiredArgsConstructor
public class HmacSignatureService {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final PaymentProperties properties;

    public String computeHmacSha256(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
            mac.init(keySpec);
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256 signature", ex);
        }
    }

    public boolean verifyWebhookSignature(PaymentProvider provider, String rawPayload, String providedSignature) {
        if (rawPayload == null || providedSignature == null || providedSignature.isBlank()) {
            return false;
        }
        String expected = computeHmacSha256(rawPayload, secretFor(provider));
        return constantTimeEquals(expected, providedSignature.trim().toLowerCase());
    }

    public String signWebhookPayload(PaymentProvider provider, String rawPayload) {
        return computeHmacSha256(rawPayload, secretFor(provider));
    }

    public String computeClientVerificationSignature(PaymentProvider provider, String orderId, String providerPaymentId) {
        return computeHmacSha256(orderId + "|" + providerPaymentId, secretFor(provider));
    }

    public boolean verifyClientSignature(PaymentProvider provider, String orderId, String providerPaymentId, String signature) {
        if (orderId == null || providerPaymentId == null || signature == null || signature.isBlank()) {
            return false;
        }
        String expected = computeClientVerificationSignature(provider, orderId, providerPaymentId);
        return constantTimeEquals(expected, signature.trim().toLowerCase());
    }

    public String generateCheckoutToken(String orderId, Instant expiresAt) {
        long expEpoch = expiresAt.getEpochSecond();
        String data = orderId + "|" + expEpoch;
        String sig = computeHmacSha256(data, properties.getCheckoutTokenSecret());
        return expEpoch + "." + sig;
    }

    public boolean verifyCheckoutToken(String orderId, String token) {
        if (orderId == null || token == null || !token.contains(".")) {
            return false;
        }
        String[] parts = token.split("\\.", 2);
        try {
            long expEpoch = Long.parseLong(parts[0]);
            if (Instant.now().getEpochSecond() > expEpoch + 300) {
                // Allow slight grace window so late-payment auto-refund demo works on checkout UI
                return false;
            }
            String expectedSig = computeHmacSha256(orderId + "|" + expEpoch, properties.getCheckoutTokenSecret());
            return constantTimeEquals(expectedSig, parts[1].trim().toLowerCase());
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private String secretFor(PaymentProvider provider) {
        return switch (provider) {
            case RAZORPAY -> properties.getRazorpayWebhookSecret();
            case PAYU -> properties.getPayuWebhookSecret();
            case CCAVENUE -> properties.getCcavenueWebhookSecret();
        };
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}