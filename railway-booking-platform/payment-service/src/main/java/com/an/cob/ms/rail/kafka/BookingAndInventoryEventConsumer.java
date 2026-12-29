package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.BookingFailedEvent;
import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.dto.SeatLockExpiredEvent;
import com.an.cob.ms.rail.entity.ProcessedEvent;
import com.an.cob.ms.rail.entity.ProcessedEventId;
import com.an.cob.ms.rail.repository.ProcessedEventRepository;
import com.an.cob.ms.rail.service.PaymentService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes {@code BookingFailed} (from booking-events) and {@code SeatLockExpired}
 * (from booking-events or inventory-events) with idempotent ({@link ProcessedEvent}) deduplication.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingAndInventoryEventConsumer {

    private static final String CONSUMER_NAME = "payment-service-lifecycle-events";
    private static final String EVENT_BOOKING_FAILED = "BookingFailed";
    private static final String EVENT_SEAT_LOCK_EXPIRED = "SeatLockExpired";
    private static final String CORRELATION_ID_KEY = "X-Correlation-ID";

    private final ProcessedEventRepository processedEventRepository;
    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = {
                    "${app.kafka.topics.booking-events:booking-events}",
                    "${app.kafka.topics.inventory-events:inventory-events}"
            },
            groupId = "${spring.kafka.consumer.group-id:payment-service}"
    )
    public void onLifecycleEvent(DomainEvent event) {
        if (event == null || event.eventId() == null || event.eventType() == null) {
            log.warn("[payment-service] Ignoring malformed event on lifecycle topic");
            return;
        }

        if (!EVENT_BOOKING_FAILED.equals(event.eventType())
                && !EVENT_SEAT_LOCK_EXPIRED.equals(event.eventType())) {
            log.debug("[payment-service] Skipping non-target eventType={} eventId={}",
                    event.eventType(), event.eventId());
            return;
        }

        ProcessedEventId dedupKey = new ProcessedEventId(CONSUMER_NAME, event.eventId());
        if (processedEventRepository.existsById(dedupKey)) {
            log.info("[payment-service] Duplicate lifecycle event skipped eventId={} type={}",
                    event.eventId(), event.eventType());
            return;
        }

        try (MDC.MDCCloseable ignored = MDC.putCloseable(
                CORRELATION_ID_KEY,
                event.correlationId() != null ? event.correlationId() : event.eventId())) {

            if (EVENT_BOOKING_FAILED.equals(event.eventType())) {
                BookingFailedEvent payload = objectMapper.treeToValue(event.payload(), BookingFailedEvent.class);
                paymentService.handleBookingFailed(payload);
            } else {
                SeatLockExpiredEvent payload = objectMapper.treeToValue(event.payload(), SeatLockExpiredEvent.class);
                paymentService.handleSeatLockExpired(payload);
            }

            processedEventRepository.save(new ProcessedEvent(CONSUMER_NAME, event.eventId(), event.aggregationId()));
            log.info("[payment-service] Processed {} eventId={} aggregateId={}",
                    event.eventType(), event.eventId(), event.aggregationId());

        } catch (JsonProcessingException ex) {
            log.error("[payment-service] Failed to deserialize {} payload eventId={}",
                    event.eventType(), event.eventId(), ex);
            throw new IllegalStateException("Malformed " + event.eventType() + " payload", ex);
        }
    }
}