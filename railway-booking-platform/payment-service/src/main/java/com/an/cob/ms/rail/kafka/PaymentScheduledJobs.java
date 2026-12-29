package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Scheduled maintenance & reconciliation jobs:
 * 1. Stuck PROCESSING payment verifier (> 5 minutes)
 * 2. Daily gateway vs internal DB reconciliation job
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentScheduledJobs {

    private final PaymentService paymentService;

    @Scheduled(fixedDelayString = "${app.payment.stuck-verifier-poll-ms:60000}")
    public void sweepStuckProcessingPayments() {
        int resolved = paymentService.verifyStuckProcessingPayments();
        if (resolved > 0) {
            log.info("[payment-service] Stuck payment verifier resolved {} payments", resolved);
        }
    }

    @Scheduled(cron = "${app.payment.reconciliation-cron:0 0 2 * * *}", zone = "UTC")
    public void runDailyReconciliation() {
        LocalDate yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        int mismatches = paymentService.runDailyReconciliation(yesterday);
        if (mismatches > 0) {
            log.warn("[payment-service] Daily reconciliation for {} flagged {} mismatches", yesterday, mismatches);
        }
    }
}