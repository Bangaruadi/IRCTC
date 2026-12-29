package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.config.PaymentProperties;
import com.an.cob.ms.rail.exception.RateLimitExceededException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

/**
 * Fail-open Redis helper for:
 * 1. Idempotency cache: payment:idempotency:{bookingId} -> paymentId (24h TTL)
 * 2. Checkout session cache: payment:session:{orderId} -> paymentId (5m TTL)
 * 3. Per-user payment initiation rate limiter: 10 initiations/min/user (fraud prevention)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentRedisService {

    private static final String IDEMPOTENCY_PREFIX = "payment:idempotency:";
    private static final String SESSION_PREFIX = "payment:session:";
    private static final String RATE_LIMIT_PREFIX = "payment:ratelimit:";

    private final StringRedisTemplate redisTemplate;
    private final PaymentProperties properties;

    public Optional<String> getIdempotentPaymentId(String bookingId) {
        try {
            return Optional.ofNullable(redisTemplate.opsForValue().get(IDEMPOTENCY_PREFIX + bookingId));
        } catch (Exception ex) {
            log.warn("[payment-service] Redis unavailable during idempotency lookup for bookingId={}: {}",
                    bookingId, ex.getMessage());
            return Optional.empty();
        }
    }

    public void cacheIdempotentPaymentId(String bookingId, String paymentId) {
        try {
            redisTemplate.opsForValue().set(
                    IDEMPOTENCY_PREFIX + bookingId,
                    paymentId,
                    Duration.ofSeconds(properties.getIdempotencyTtlSeconds())
            );
        } catch (Exception ex) {
            log.warn("[payment-service] Redis unavailable while caching idempotency key for bookingId={}: {}",
                    bookingId, ex.getMessage());
        }
    }

    public void cachePaymentSession(String orderId, String paymentId) {
        try {
            redisTemplate.opsForValue().set(
                    SESSION_PREFIX + orderId,
                    paymentId,
                    Duration.ofSeconds(properties.getSessionTtlSeconds())
            );
        } catch (Exception ex) {
            log.warn("[payment-service] Redis unavailable while caching payment session orderId={}: {}",
                    orderId, ex.getMessage());
        }
    }

    public void enforceInitiationRateLimit(String userId) {
        if (userId == null || userId.isBlank()) {
            return;
        }
        String key = RATE_LIMIT_PREFIX + userId;
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, Duration.ofMinutes(1L));
            }
            if (count != null && count > properties.getRateLimitPerMinute()) {
                throw new RateLimitExceededException(
                        "Payment initiation rate limit exceeded (" + properties.getRateLimitPerMinute()
                                + " attempts/minute). Please wait before retrying.",
                        60L
                );
            }
        } catch (RateLimitExceededException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("[payment-service] Redis unavailable during rate limit check for userId={} (failing open): {}",
                    userId, ex.getMessage());
        }
    }
}