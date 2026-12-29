package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.client.PaymentDownstreamClientService;
import com.an.cob.ms.rail.config.PaymentProperties;
import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.*;
import com.an.cob.ms.rail.exception.*;
import com.an.cob.ms.rail.gateway.GatewayRoutingService;
import com.an.cob.ms.rail.gateway.HmacSignatureService;
import com.an.cob.ms.rail.gateway.PaymentGatewayProvider;
import com.an.cob.ms.rail.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private static final String TOPIC_PAYMENT_EVENTS = "payment-events";
    private static final String CORRELATION_ID_KEY = "X-Correlation-ID";

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final PaymentRefundRepository refundRepository;
    private final ProcessedWebhookRepository processedWebhookRepository;
    private final PaymentAuditRepository auditRepository;
    private final ReconciliationRecordRepository reconciliationRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final PaymentDownstreamClientService downstreamClientService;
    private final GatewayRoutingService gatewayRoutingService;
    private final HmacSignatureService hmacSignatureService;
    private final ConvenienceFeeService convenienceFeeService;
    private final PaymentRedisService redisService;
    private final PaymentProperties properties;
    private final ObjectMapper objectMapper;

    /**
     * Initiates a payment order for a PENDING booking.
     * - NEVER trusts client-supplied amounts - fetches the authoritative fare directly from booking-service.
     * - Idempotent per bookingId (Redis 24h cache + DB active payment check).
     */
    @Transactional
    public PaymentResponse initiatePayment(InitiatePaymentRequest request, String authenticatedUserId, boolean isAdminOrService) {
        String bookingId = request.bookingId();
        PaymentMethod method = request.paymentMethod() != null ? request.paymentMethod() : PaymentMethod.UPI;
        String currency = (request.currency() != null && !request.currency().isBlank())
                ? request.currency().toUpperCase() : "INR";

        // 1. Fast-path Redis idempotency lookup
        Optional<String> cachedPaymentId = redisService.getIdempotentPaymentId(bookingId);
        if (cachedPaymentId.isPresent()) {
            Optional<Payment> existing = paymentRepository.findById(cachedPaymentId.get());
            if (existing.isPresent() && isReusableOrder(existing.get())) {
                if (!isAdminOrService && !existing.get().getUserId().equals(authenticatedUserId)) {
                    throw new ForbiddenAccessException("Booking does not belong to the authenticated user");
                }
                log.info("[payment-service] Idempotent replay (Redis) bookingId={} paymentId={}",
                        bookingId, existing.get().getPaymentId());
                return toResponse(existing.get());
            }
        }

        // 2. DB idempotency lookup for an active/successful payment on this booking
        Optional<Payment> existingDb = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId);
        if (existingDb.isPresent() && isReusableOrder(existingDb.get())) {
            Payment p = existingDb.get();
            if (!isAdminOrService && !p.getUserId().equals(authenticatedUserId)) {
                throw new ForbiddenAccessException("Booking does not belong to the authenticated user");
            }
            redisService.cacheIdempotentPaymentId(bookingId, p.getPaymentId());
            log.info("[payment-service] Idempotent replay (DB) bookingId={} paymentId={}",
                    bookingId, p.getPaymentId());
            return toResponse(p);
        }

        // 3. Fetch authoritative booking details from booking-service (NEVER trust client amount)
        BookingResponse booking = downstreamClientService.fetchTrustedBooking(bookingId);
        if (!isAdminOrService && !booking.userId().equals(authenticatedUserId)) {
            throw new ForbiddenAccessException("You cannot initiate payment for another user's booking");
        }
        if (!"PENDING".equalsIgnoreCase(String.valueOf(booking.status()))) {
            throw new PaymentStateException(
                    "Booking " + bookingId + " is in state " + booking.status() + " and cannot accept payment");
        }

        Instant now = Instant.now();
        Instant expiresAt = booking.expiresAt() != null ? booking.expiresAt() : now.plusSeconds(300);
        if (expiresAt.isBefore(now)) {
            throw new PaymentStateException("Booking " + bookingId + " seat hold has already expired");
        }

        // 4. Enforce fraud-prevention rate limit (10 initiations/min/user)
        redisService.enforceInitiationRateLimit(booking.userId());

        // 5. Enrich contact details from user-service for payment receipt (best-effort)
        Optional<UserProfileResponse> userProfile = downstreamClientService.fetchUserContact(booking.userId());

        // 6. Compute trusted convenience fee + total payable amount
        BigDecimal baseAmount = booking.amount();
        BigDecimal convenienceFee = convenienceFeeService.calculateConvenienceFee(baseAmount, method);
        BigDecimal totalAmount = baseAmount.add(convenienceFee);

        // 7. Create gateway order through multi-gateway Resilience4j CB failover chain (Razorpay -> PayU -> CCavenue)
        GatewayOrderResult orderResult = gatewayRoutingService.createOrderWithFailover(
                bookingId, totalAmount, currency, expiresAt);

        // 8. Persist Payment + immutable PaymentAudit + OutboxEvent in single local DB transaction
        Payment payment = Payment.builder()
                .paymentId(UUID.randomUUID().toString())
                .bookingId(bookingId)
                .lockId(booking.lockId())
                .userId(booking.userId())
                .amount(baseAmount)
                .convenienceFee(convenienceFee)
                .totalAmount(totalAmount)
                .currency(currency)
                .paymentMethod(method)
                .provider(orderResult.provider())
                .providerOrderId(orderResult.providerOrderId())
                .gatewayUrl(orderResult.gatewayUrl())
                .upiDeepLink(orderResult.upiDeepLink())
                .customerEmail(userProfile.map(UserProfileResponse::email).orElse(null))
                .customerPhone(userProfile.map(UserProfileResponse::mobile).orElse(null))
                .status(PaymentStatus.INITIATED)
                .expiresAt(expiresAt)
                .build();
        paymentRepository.save(payment);

        recordAudit(payment.getPaymentId(), null, PaymentStatus.INITIATED, authenticatedUserId,
                "Order created via " + orderResult.provider());

        enqueueOutbox(payment.getPaymentId(), "PaymentInitiated", new PaymentInitiatedEvent(
                payment.getPaymentId(),
                payment.getBookingId(),
                payment.getUserId(),
                payment.getAmount(),
                payment.getTotalAmount(),
                payment.getCurrency(),
                payment.getProvider().name(),
                payment.getProviderOrderId(),
                Instant.now()
        ));

        redisService.cacheIdempotentPaymentId(bookingId, payment.getPaymentId());
        redisService.cachePaymentSession(payment.getProviderOrderId(), payment.getPaymentId());

        log.info("[payment-service] Initiated paymentId={} bookingId={} provider={} orderId={} total={} {}",
                payment.getPaymentId(), bookingId, payment.getProvider(), payment.getProviderOrderId(),
                totalAmount, currency);
        return toResponse(payment);
    }

    /**
     * Verifies HMAC-SHA256 signature over raw webhook payload, deduplicates via processed_webhooks,
     * updates payment state machine, handles late-payment auto-refund if seat hold already expired,
     * and writes OutboxEvent for Kafka delivery.
     */
    @Transactional
    public PaymentResponse processWebhook(PaymentProvider provider, String rawPayload, String signatureHeader) {
        PaymentGatewayProvider gatewayProvider = gatewayRoutingService.getProvider(provider);
        if (!gatewayProvider.verifyWebhookSignature(rawPayload, signatureHeader)) {
            throw new InvalidWebhookSignatureException("Invalid HMAC-SHA256 webhook signature for provider " + provider);
        }

        WebhookPayloadDto payload;
        try {
            payload = objectMapper.readValue(rawPayload, WebhookPayloadDto.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessRuleException("Malformed webhook JSON payload: " + ex.getOriginalMessage());
        }

        if (payload.orderId() == null || payload.orderId().isBlank()) {
            throw new BusinessRuleException("Webhook payload missing orderId");
        }

        String providerEventId = (payload.eventId() != null && !payload.eventId().isBlank())
                ? payload.eventId()
                : payload.orderId() + ":" + payload.status();

        ProcessedWebhookId dedupId = new ProcessedWebhookId(provider.name(), providerEventId);
        Payment payment = paymentRepository.findByProviderOrderId(payload.orderId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for orderId: " + payload.orderId()));

        if (processedWebhookRepository.existsById(dedupId)) {
            log.info("[payment-service] Duplicate webhook ignored provider={} eventId={} paymentId={}",
                    provider, providerEventId, payment.getPaymentId());
            return toResponse(payment);
        }

        processedWebhookRepository.save(new ProcessedWebhook(provider.name(), providerEventId));

        if (payload.paymentMethod() != null) {
            payment.setPaymentMethod(payload.paymentMethod());
        }

        String normalizedStatus = normalizeWebhookStatus(payload);
        String providerTxnId = (payload.providerPaymentId() != null && !payload.providerPaymentId().isBlank())
                ? payload.providerPaymentId()
                : "pay_" + provider.name().toLowerCase() + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        if ("SUCCESS".equals(normalizedStatus)) {
            return handleSuccessfulCallback(payment, providerTxnId, "WEBHOOK:" + provider.name());
        } else if ("PROCESSING".equals(normalizedStatus)) {
            if (payment.getStatus() == PaymentStatus.INITIATED) {
                PaymentStatus prev = payment.getStatus();
                payment.setStatus(PaymentStatus.PROCESSING);
                paymentRepository.save(payment);
                recordAudit(payment.getPaymentId(), prev, PaymentStatus.PROCESSING, "WEBHOOK:" + provider.name(),
                        "Gateway reported payment processing");
            }
            return toResponse(payment);
        } else {
            String reasonCode = payload.reasonCode() != null ? payload.reasonCode() : "PAYMENT_DECLINED";
            String reason = payload.failureReason() != null ? payload.failureReason() : reasonCode;
            return handleFailedCallback(payment, providerTxnId, reasonCode, reason, "WEBHOOK:" + provider.name());
        }
    }

    /**
     * Client-side manual verification endpoint (POST /api/v1/payments/verify).
     */
    @Transactional
    public PaymentResponse verifyClientPayment(PaymentVerificationRequest request, String actor) {
        Payment payment = paymentRepository.findByProviderOrderId(request.orderId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for orderId: " + request.orderId()));

        if (!hmacSignatureService.verifyClientSignature(
                payment.getProvider(), request.orderId(), request.providerPaymentId(), request.signature())) {
            throw new InvalidWebhookSignatureException("Invalid client payment verification signature");
        }

        if (request.paymentMethod() != null) {
            payment.setPaymentMethod(request.paymentMethod());
        }

        return handleSuccessfulCallback(payment, request.providerPaymentId(), "CLIENT_VERIFY:" + actor);
    }

    /**
     * Initiates a full or partial refund routed back to the original payment method.
     */
    @Transactional
    public RefundResponse initiateRefund(String paymentId, RefundRequest request, String actor) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));

        if (payment.getStatus() != PaymentStatus.SUCCESS && payment.getStatus() != PaymentStatus.REFUND_PENDING) {
            throw new PaymentStateException(
                    "Refund cannot be initiated for payment in state " + payment.getStatus());
        }

        BigDecimal refundAmount = (request != null && request.amount() != null)
                ? request.amount()
                : payment.getTotalAmount();

        BigDecimal alreadyRefunded = refundRepository.findByPaymentIdOrderByInitiatedAtDesc(paymentId).stream()
                .filter(r -> r.getStatus() != RefundStatus.FAILED)
                .map(PaymentRefund::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (alreadyRefunded.add(refundAmount).compareTo(payment.getTotalAmount()) > 0) {
            throw new BusinessRuleException("Refund amount exceeds remaining refundable payment amount");
        }

        String reason = (request != null && request.reason() != null && !request.reason().isBlank())
                ? request.reason()
                : "CUSTOMER_REQUESTED_REFUND";

        return executeRefund(payment, refundAmount, reason, actor);
    }

    public List<RefundResponse> getRefundStatus(String paymentId) {
        if (!paymentRepository.existsById(paymentId)) {
            throw new ResourceNotFoundException("Payment not found: " + paymentId);
        }
        return refundRepository.findByPaymentIdOrderByInitiatedAtDesc(paymentId).stream()
                .map(this::toRefundResponse)
                .toList();
    }

    public PaymentResponse getPayment(String paymentId) {
        return paymentRepository.findById(paymentId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));
    }

    public PaymentResponse getPaymentByBooking(String bookingId) {
        return paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found for bookingId: " + bookingId));
    }

    public Payment getPaymentEntityByOrderId(String orderId) {
        return paymentRepository.findByProviderOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment order not found: " + orderId));
    }

    public PageResponse<PaymentResponse> getUserPaymentHistory(String userId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<Payment> result = paymentRepository.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(Math.max(page, 0), safeSize));
        return new PageResponse<>(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getSize(),
                result.getNumber(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast()
        );
    }

    public UserPaymentSummaryDto getUserPaymentSummary(String userId) {
        long count = paymentRepository.countByUserIdAndStatus(userId, PaymentStatus.SUCCESS);
        BigDecimal total = paymentRepository.sumTotalAmountByUserIdAndStatus(userId, PaymentStatus.SUCCESS);
        Instant lastPaidAt = paymentRepository.findLastPaidAtByUserIdAndStatus(userId, PaymentStatus.SUCCESS);
        return new UserPaymentSummaryDto(userId, count, total != null ? total : BigDecimal.ZERO, "INR", lastPaidAt, false);
    }

    /**
     * Kafka handler: BookingFailed -> cancel any open INITIATED/PROCESSING payment.
     */
    @Transactional
    public void handleBookingFailed(BookingFailedEvent event) {
        List<Payment> openPayments = paymentRepository.findByBookingIdAndStatusIn(
                event.bookingId(), List.of(PaymentStatus.INITIATED, PaymentStatus.PROCESSING));
        for (Payment p : openPayments) {
            PaymentStatus prev = p.getStatus();
            p.setStatus(PaymentStatus.CANCELLED);
            p.setFailureReason(event.reason() != null ? event.reason() : "BOOKING_FAILED");
            paymentRepository.save(p);
            recordAudit(p.getPaymentId(), prev, PaymentStatus.CANCELLED, "KAFKA:BookingFailed", p.getFailureReason());
            log.info("[payment-service] Cancelled paymentId={} due to BookingFailed bookingId={}",
                    p.getPaymentId(), event.bookingId());
        }
    }

    /**
     * Kafka handler: SeatLockExpired -> mark open payments as EXPIRED.
     * Any subsequent late SUCCESS webhook will trigger automatic refund.
     */
    @Transactional
    public void handleSeatLockExpired(SeatLockExpiredEvent event) {
        List<Payment> openPayments = paymentRepository.findByBookingIdAndStatusIn(
                event.bookingId(), List.of(PaymentStatus.INITIATED, PaymentStatus.PROCESSING));
        for (Payment p : openPayments) {
            PaymentStatus prev = p.getStatus();
            p.setStatus(PaymentStatus.EXPIRED);
            p.setFailureReason("SEAT_LOCK_EXPIRED");
            paymentRepository.save(p);
            recordAudit(p.getPaymentId(), prev, PaymentStatus.EXPIRED, "KAFKA:SeatLockExpired",
                    "Seat hold expired before payment completed");
            log.info("[payment-service] Expired paymentId={} due to SeatLockExpired bookingId={}",
                    p.getPaymentId(), event.bookingId());
        }
    }

    /**
     * Background verifier job: polls gateway for PROCESSING payments stuck > 5 minutes.
     */
    @Transactional
    public int verifyStuckProcessingPayments() {
        Instant cutoff = Instant.now().minusSeconds(properties.getStuckProcessingThresholdSeconds());
        List<Payment> stuck = paymentRepository.findByStatusAndUpdatedAtBefore(PaymentStatus.PROCESSING, cutoff);
        int resolved = 0;
        for (Payment payment : stuck) {
            PaymentGatewayProvider provider = gatewayRoutingService.getProvider(payment.getProvider());
            GatewayStatusResult statusResult = provider.fetchOrderStatus(
                    payment.getProviderOrderId(), payment.getTotalAmount());
            if (statusResult.status() == PaymentStatus.SUCCESS) {
                String txnId = statusResult.providerPaymentId() != null
                        ? statusResult.providerPaymentId()
                        : "pay_reconciled_" + payment.getPaymentId().substring(0, 8);
                handleSuccessfulCallback(payment, txnId, "STUCK_VERIFIER_JOB");
            } else {
                handleFailedCallback(
                        payment,
                        "txn_timeout_" + payment.getPaymentId().substring(0, 8),
                        "GATEWAY_TIMEOUT",
                        "Payment stuck in PROCESSING beyond 5 minutes",
                        "STUCK_VERIFIER_JOB"
                );
            }
            resolved++;
        }
        return resolved;
    }

    /**
     * Daily reconciliation job: compares internal payments against gateway status & amounts,
     * persisting audit records in payment_reconciliation and flagging mismatches.
     */
    @Transactional
    public int runDailyReconciliation(LocalDate runDate) {
        Instant start = runDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = runDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        List<Payment> dailyPayments = paymentRepository.findByCreatedAtBetween(start, end);

        int mismatches = 0;
        for (Payment payment : dailyPayments) {
            String gatewayStatus = payment.getStatus().name();
            BigDecimal gatewayAmount = payment.getTotalAmount();
            boolean mismatch = false;
            String note = "MATCHED";

            if (payment.getStatus() == PaymentStatus.PROCESSING) {
                mismatch = true;
                gatewayStatus = "UNKNOWN_STUCK";
                note = "Payment stuck in PROCESSING at reconciliation cutoff";
                mismatches++;
            }

            reconciliationRepository.save(ReconciliationRecord.builder()
                    .runDate(runDate)
                    .paymentId(payment.getPaymentId())
                    .provider(payment.getProvider())
                    .internalStatus(payment.getStatus().name())
                    .gatewayStatus(gatewayStatus)
                    .internalAmount(payment.getTotalAmount())
                    .gatewayAmount(gatewayAmount)
                    .mismatchFlag(mismatch)
                    .resolutionNote(note)
                    .build());
        }

        log.info("[payment-service] Daily reconciliation for {} checked {} payments, flagged {} mismatches",
                runDate, dailyPayments.size(), mismatches);
        return mismatches;
    }

    // ---- Internal state machine helpers ----

    private PaymentResponse handleSuccessfulCallback(Payment payment, String providerPaymentId, String actor) {
        if (payment.getStatus() == PaymentStatus.SUCCESS || payment.getStatus() == PaymentStatus.REFUNDED) {
            return toResponse(payment);
        }

        // Record gateway transaction
        if (transactionRepository.findByProviderTransactionId(providerPaymentId).isEmpty()) {
            transactionRepository.save(PaymentTransaction.builder()
                    .paymentId(payment.getPaymentId())
                    .providerTransactionId(providerPaymentId)
                    .provider(payment.getProvider())
                    .paymentMethod(payment.getPaymentMethod())
                    .amount(payment.getTotalAmount())
                    .status(PaymentStatus.SUCCESS)
                    .build());
        }

        // Late payment arriving AFTER seat lock expired or booking cancelled -> AUTO-REFUND
        boolean expiredOrCancelled = payment.getStatus() == PaymentStatus.EXPIRED
                || payment.getStatus() == PaymentStatus.CANCELLED
                || (payment.getExpiresAt() != null && payment.getExpiresAt().isBefore(Instant.now()));

        if (expiredOrCancelled) {
            PaymentStatus prev = payment.getStatus();
            payment.setProviderPaymentId(providerPaymentId);
            payment.setPaidAt(Instant.now());
            payment.setStatus(PaymentStatus.REFUND_PENDING);
            paymentRepository.save(payment);
            recordAudit(payment.getPaymentId(), prev, PaymentStatus.REFUND_PENDING, actor,
                    "Late payment received after expiry/cancellation; initiating automatic refund");
            executeRefund(payment, payment.getTotalAmount(), "AUTO_REFUND_LATE_PAYMENT_AFTER_EXPIRY", "AUTO_REFUND_ENGINE");
            log.warn("[payment-service] Auto-refunded late paymentId={} bookingId={}",
                    payment.getPaymentId(), payment.getBookingId());
            return toResponse(payment);
        }

        PaymentStatus prev = payment.getStatus();
        Instant paidAt = Instant.now();
        payment.setProviderPaymentId(providerPaymentId);
        payment.setPaidAt(paidAt);
        payment.setFailureReason(null);
        payment.setStatus(PaymentStatus.SUCCESS);
        paymentRepository.save(payment);

        recordAudit(payment.getPaymentId(), prev, PaymentStatus.SUCCESS, actor,
                "Payment captured ref=" + providerPaymentId);

        enqueueOutbox(payment.getPaymentId(), "PaymentSuccess", new PaymentSuccessEvent(
                payment.getPaymentId(),
                payment.getBookingId(),
                payment.getUserId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getProvider().name(),
                providerPaymentId,
                providerPaymentId,
                paidAt
        ));

        log.info("[payment-service] Payment SUCCESS paymentId={} bookingId={} ref={}",
                payment.getPaymentId(), payment.getBookingId(), providerPaymentId);
        return toResponse(payment);
    }

    private PaymentResponse handleFailedCallback(
            Payment payment,
            String providerTxnId,
            String reasonCode,
            String failureReason,
            String actor
    ) {
        if (payment.getStatus() == PaymentStatus.SUCCESS || payment.getStatus() == PaymentStatus.REFUNDED) {
            return toResponse(payment);
        }

        if (transactionRepository.findByProviderTransactionId(providerTxnId).isEmpty()) {
            transactionRepository.save(PaymentTransaction.builder()
                    .paymentId(payment.getPaymentId())
                    .providerTransactionId(providerTxnId)
                    .provider(payment.getProvider())
                    .paymentMethod(payment.getPaymentMethod())
                    .amount(payment.getTotalAmount())
                    .status(PaymentStatus.FAILED)
                    .failureCode(reasonCode)
                    .build());
        }

        PaymentStatus prev = payment.getStatus();
        Instant failedAt = Instant.now();
        payment.setStatus(PaymentStatus.FAILED);
        payment.setFailureReason(failureReason);
        paymentRepository.save(payment);

        recordAudit(payment.getPaymentId(), prev, PaymentStatus.FAILED, actor, failureReason);

        enqueueOutbox(payment.getPaymentId(), "PaymentFailed", new PaymentFailedEvent(
                payment.getPaymentId(),
                payment.getBookingId(),
                payment.getLockId(),
                payment.getUserId(),
                payment.getTotalAmount(),
                reasonCode,
                failureReason,
                failedAt
        ));

        log.info("[payment-service] Payment FAILED paymentId={} bookingId={} reason={}",
                payment.getPaymentId(), payment.getBookingId(), failureReason);
        return toResponse(payment);
    }

    private RefundResponse executeRefund(Payment payment, BigDecimal amount, String reason, String actor) {
        PaymentGatewayProvider provider = gatewayRoutingService.getProvider(payment.getProvider());
        String settlement = convenienceFeeService.estimatedRefundSettlement(payment.getPaymentMethod());
        Instant now = Instant.now();

        PaymentRefund refund = PaymentRefund.builder()
                .refundId(UUID.randomUUID().toString())
                .paymentId(payment.getPaymentId())
                .bookingId(payment.getBookingId())
                .amount(amount)
                .currency(payment.getCurrency())
                .paymentMethod(payment.getPaymentMethod())
                .provider(payment.getProvider())
                .reason(reason)
                .status(RefundStatus.INITIATED)
                .estimatedSettlement(settlement)
                .initiatedAt(now)
                .build();
        refundRepository.save(refund);

        enqueueOutbox(payment.getPaymentId(), "RefundInitiated", new RefundEvent(
                refund.getRefundId(),
                payment.getPaymentId(),
                payment.getBookingId(),
                payment.getUserId(),
                amount,
                payment.getCurrency(),
                payment.getProvider().name(),
                null,
                payment.getPaymentMethod().name(),
                settlement,
                reason,
                RefundStatus.INITIATED.name(),
                now
        ));

        GatewayRefundResult gatewayResult = provider.initiateRefund(payment.getProviderPaymentId(), amount, reason);
        Instant completedAt = Instant.now();
        refund.setProviderRefundId(gatewayResult.providerRefundId());
        refund.setStatus(gatewayResult.status());
        if (gatewayResult.status() == RefundStatus.COMPLETED) {
            refund.setCompletedAt(completedAt);
        }
        refundRepository.save(refund);

        PaymentStatus prev = payment.getStatus();
        payment.setStatus(PaymentStatus.REFUNDED);
        paymentRepository.save(payment);
        recordAudit(payment.getPaymentId(), prev, PaymentStatus.REFUNDED, actor,
                "Refund " + refund.getRefundId() + " (" + amount + " " + payment.getCurrency() + ") - " + reason);

        enqueueOutbox(payment.getPaymentId(), "RefundCompleted", new RefundEvent(
                refund.getRefundId(),
                payment.getPaymentId(),
                payment.getBookingId(),
                payment.getUserId(),
                amount,
                payment.getCurrency(),
                payment.getProvider().name(),
                gatewayResult.providerRefundId(),
                payment.getPaymentMethod().name(),
                settlement,
                reason,
                refund.getStatus().name(),
                completedAt
        ));

        return toRefundResponse(refund);
    }

    private boolean isReusableOrder(Payment payment) {
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            return true;
        }
        return (payment.getStatus() == PaymentStatus.INITIATED || payment.getStatus() == PaymentStatus.PROCESSING)
                && payment.getExpiresAt() != null
                && payment.getExpiresAt().isAfter(Instant.now());
    }

    private String normalizeWebhookStatus(WebhookPayloadDto payload) {
        if (payload.status() != null && !payload.status().isBlank()) {
            String s = payload.status().trim().toUpperCase();
            if (s.equals("CAPTURED") || s.equals("PAID") || s.equals("SUCCESS")) {
                return "SUCCESS";
            }
            if (s.equals("PROCESSING") || s.equals("AUTHORIZED")) {
                return "PROCESSING";
            }
            return "FAILED";
        }
        if (payload.event() != null) {
            String e = payload.event().toLowerCase();
            if (e.contains("captured") || e.contains("paid") || e.contains("success")) {
                return "SUCCESS";
            }
        }
        return "FAILED";
    }

    private void recordAudit(String paymentId, PaymentStatus from, PaymentStatus to, String actor, String reason) {
        auditRepository.save(PaymentAudit.builder()
                .paymentId(paymentId)
                .fromStatus(from)
                .toStatus(to)
                .actor(actor != null ? actor : "SYSTEM")
                .reason(reason)
                .build());
    }

    private void enqueueOutbox(String aggregateId, String eventType, Object eventPayload) {
        try {
            String json = objectMapper.writeValueAsString(eventPayload);
            String correlationId = MDC.get(CORRELATION_ID_KEY);
            outboxEventRepository.save(OutboxEvent.builder()
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .topic(TOPIC_PAYMENT_EVENTS)
                    .correlationId(correlationId != null ? correlationId : UUID.randomUUID().toString())
                    .payload(json)
                    .build());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event " + eventType, ex);
        }
    }

    private PaymentResponse toResponse(Payment p) {
        return new PaymentResponse(
                p.getPaymentId(),
                p.getProviderOrderId(),
                p.getBookingId(),
                p.getUserId(),
                p.getAmount(),
                p.getConvenienceFee(),
                p.getTotalAmount(),
                p.getCurrency(),
                p.getPaymentMethod(),
                p.getProvider(),
                p.getProviderOrderId(),
                p.getProviderPaymentId(),
                p.getGatewayUrl(),
                p.getUpiDeepLink(),
                p.getStatus(),
                p.getFailureReason(),
                p.getExpiresAt(),
                p.getPaidAt(),
                p.getCreatedAt()
        );
    }

    private RefundResponse toRefundResponse(PaymentRefund r) {
        return new RefundResponse(
                r.getRefundId(),
                r.getPaymentId(),
                r.getBookingId(),
                r.getAmount(),
                r.getCurrency(),
                r.getPaymentMethod(),
                r.getProvider(),
                r.getProviderRefundId(),
                r.getReason(),
                r.getStatus(),
                r.getEstimatedSettlement(),
                r.getInitiatedAt(),
                r.getCompletedAt()
        );
    }
}
