package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.config.BookingProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

/**
 * Fail-open Redis cache for:
 * - 24h Idempotency fast-path: (@code booking:idempotency:{userId}:{key}) -> (@code bookingId)
 * - 5-min Booking checkout session: (@code booking:session:{bookingId}) -> (@code gatewayUrl)
 * MySQL (@code booking_idempotency) and (@code bookings) remain the durable ACID source of truth.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BookingRedisService {

    private static final String IDEM_PREFIX = "booking:idempotency:";
    private static final String SESSION_PREFIX = "booking:session:";

    private final StringRedisTemplate redisTemplate;
    private final BookingProperties bookingProperties;

    public Optional<String> getIdempotentBookingId(String userId, String idempotencyKey) {
        try {
            String val = redisTemplate.opsForValue().get(idempotencyKey(userId, idempotencyKey));
            return Optional.ofNullable(val);
        } catch (Exception ex) {
            log.warn("[booking-service] Redis unavailable during idempotency lookup (falling back to DB): {}",
                    ex.getMessage());
            return Optional.empty();
        }
    }

    public void cacheIdempotentBookingId(String userId, String idempotencyKey, String bookingId) {
        try {
            redisTemplate.opsForValue().set(
                    idempotencyKey(userId, idempotencyKey),
                    bookingId,
                    Duration.ofSeconds(bookingProperties.getIdempotencyTtlSeconds()));
        } catch (Exception ex) {
            log.warn("[booking-service] Redis unavailable during idempotency cache write: {}", ex.getMessage());
        }
    }

    public void cacheBookingSession(String bookingId, String sessionPayload) {
        try {
            redisTemplate.opsForValue().set(
                    SESSION_PREFIX + bookingId,
                    sessionPayload,
                    Duration.ofSeconds(bookingProperties.getSeatHoldTtlSeconds()));
        } catch (Exception ex) {
            log.warn("[booking-service] Redis unavailable during session cache write: {}", ex.getMessage());
        }
    }

    public void evictBookingSession(String bookingId) {
        try {
            redisTemplate.delete(SESSION_PREFIX + bookingId);
        } catch (Exception ex) {
            log.warn("[booking-service] Redis unavailable during session eviction: {}", ex.getMessage());
        }
    }

    private String idempotencyKey(String userId, String key) {
        return IDEM_PREFIX + userId + ":" + key;
    }
}