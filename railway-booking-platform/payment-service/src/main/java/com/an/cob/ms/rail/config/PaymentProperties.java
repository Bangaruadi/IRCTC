package com.an.cob.ms.rail.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.payment")
@Getter
@Setter
public class PaymentProperties {

    private String publicGatewayBaseUrl = "http://localhost:8086";
    private String checkoutTokenSecret = "rail-checkout-token-hmac-secret-key-2026-change-in-prod";
    private String razorpayWebhookSecret = "rzp_test_webhook_secret_2026";
    private String payuWebhookSecret = "payu_test_webhook_secret_2026";
    private String ccavenueWebhookSecret = "ccav_test_webhook_secret_2026";

    private long idempotencyTtlSeconds = 86400L;
    private long sessionTtlSeconds = 300L;
    private int rateLimitPerMinute = 10;

    private long outboxPollMs = 2000L;
    private int outboxBatchSize = 50;

    private long stuckProcessingThresholdSeconds = 300L;
    private long stuckVerifierPollMs = 60000L;
    private String reconciliationCron = "0 0 2 * * *";
    private long simulatorLatencyMs = 800L;
}