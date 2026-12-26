package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.dto.PaymentFailedEvent;
import com.an.cob.ms.rail.entity.ProcessedEvent;
import com.an.cob.ms.rail.entity.ProcessedEventId;
import com.an.cob.ms.rail.repository.ProcessedEventRepository;
import com.an.cob.ms.rail.service.InventoryLockService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consumes {@code PaymentFailed} events from {@code payment-events} topic
 * to immediately rollback and release active Redis seat locks and reset DB rows to AVAILABLE.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentEventConsumer {

    private static final String CONSUMER_NAME = "inventory-service-payment-events";
    private static final String EVENT_PAYMENT_FAILED = "PaymentFailed";
    private static final String CORRELATION_ID_KEY = "X-Correlation-ID";

    private final ProcessedEventRepository processedEventRepository;
    private final InventoryLockService inventoryLockService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.topics.payment-events:payment-events}",
            groupId = "${spring.kafka.consumer.group-id:inventory-service}"
    )
    @Transactional
    public void onPaymentEvent(DomainEvent event) {
        if (event == null || event.eventId() == null || event.eventType() == null) {
            log.warn("[inventory-service] Ignoring malformed event on payment-events topic");
            return;
        }

        if (!EVENT_PAYMENT_FAILED.equals(event.eventType())) {
            log.debug("[inventory-service] Skipping non-target eventType={} eventId={} on payment-events",
                    event.eventType(), event.eventId());
            return;
        }

        ProcessedEventId dedupKey = new ProcessedEventId(CONSUMER_NAME, event.eventId());
        if (processedEventRepository.existsById(dedupKey)) {
            log.info("[inventory-service] Duplicate event skipped: eventId={} type={}",
                    event.eventId(), event.eventType());
            return;
        }

        try (MDC.MDCCloseable ignored = MDC.putCloseable(
                CORRELATION_ID_KEY,
                event.correlationId() != null ? event.correlationId() : event.eventId())) {

            PaymentFailedEvent payload = objectMapper.treeToValue(
                    event.payload(), PaymentFailedEvent.class);

            if (payload.lockId() != null && !payload.lockId().isBlank()) {
                inventoryLockService.releaseLock(payload.lockId(), "PAYMENT_FAILED");
            } else if (payload.bookingId() != null && !payload.bookingId().isBlank()) {
                inventoryLockService.releaseLocksByBookingId(payload.bookingId(), "PAYMENT_FAILED");
            }

            processedEventRepository.save(
                    new ProcessedEvent(CONSUMER_NAME, event.eventId(), event.eventType()));

            log.info("[inventory-service] Rolled back seat locks for PaymentFailed eventId={} bookingId={} lockId={}",
                    event.eventId(), payload.bookingId(), payload.lockId());

        } catch (JsonProcessingException ex) {
            log.error("[inventory-service] Failed to deserialize PaymentFailed payload eventId={}",
                    event.eventId(), ex);
            throw new IllegalStateException("Malformed PaymentFailed payload", ex);
        }
    }
}