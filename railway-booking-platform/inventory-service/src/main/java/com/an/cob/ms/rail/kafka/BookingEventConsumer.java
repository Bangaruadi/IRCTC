package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.BookingInitiatedEvent;
import com.an.cob.ms.rail.dto.DomainEvent;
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
 * Consumes {@code BookingInitiated} events from {@code booking-events} topic
 * to register local hold-timer state idempotently.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingEventConsumer {

    private static final String CONSUMER_NAME = "inventory-service-booking-events";
    private static final String EVENT_BOOKING_INITIATED = "BookingInitiated";
    private static final String CORRELATION_ID_KEY = "X-Correlation-ID";

    private final ProcessedEventRepository processedEventRepository;
    private final InventoryLockService inventoryLockService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.topics.booking-events:booking-events}",
            groupId = "${spring.kafka.consumer.group-id:inventory-service}"
    )
    @Transactional
    public void onBookingEvent(DomainEvent event) {
        if (event == null || event.eventId() == null || event.eventType() == null) {
            log.warn("[inventory-service] Ignoring malformed event on booking-events topic");
            return;
        }

        if (!EVENT_BOOKING_INITIATED.equals(event.eventType())) {
            log.debug("[inventory-service] Skipping non-target eventType={} eventId={} on booking-events",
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

            BookingInitiatedEvent payload = objectMapper.treeToValue(
                    event.payload(), BookingInitiatedEvent.class);

            inventoryLockService.registerBookingTimer(payload);

            processedEventRepository.save(
                    new ProcessedEvent(CONSUMER_NAME, event.eventId(), event.eventType()));

            log.info("[inventory-service] Processed {} eventId={} bookingId={} lockId={}",
                    event.eventType(), event.eventId(), payload.bookingId(), payload.lockId());

        } catch (JsonProcessingException ex) {
            log.error("[inventory-service] Failed to deserialize BookingInitiated payload eventId={}",
                    event.eventId(), ex);
            throw new IllegalStateException("Malformed BookingInitiated payload", ex);
        }
    }
}