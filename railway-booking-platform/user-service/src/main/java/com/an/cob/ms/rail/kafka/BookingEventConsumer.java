package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.BookingConfirmedEvent;
import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.entity.ProcessedEvent;
import com.an.cob.ms.rail.entity.ProcessedEventId;
import com.an.cob.ms.rail.repository.ProcessedEventRepository;
import com.an.cob.ms.rail.service.UserProfileService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consumes booking lifecycle events from 'booking-events' topic.
 * Handles 'BookingConfirmed' emitted by booking-service to update user travel statistics idempotently.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingEventConsumer {

    private static final String CONSUMER_NAME = "user-service-booking-events";
    private static final String EVENT_BOOKING_CONFIRMED = "BookingConfirmed";
    private static final String CORRELATION_ID_KEY = "X-Correlation-Id";

    private final ProcessedEventRepository processedEventRepository;
    private final UserProfileService userProfileService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.topics.booking-events:booking-events}",
            groupId = "${spring.kafka.consumer.group-id:user-service}"
    )
    @Transactional
    public void onBookingEvent(DomainEvent event) {
        if (event == null || event.eventId() == null || event.eventType() == null) {
            log.warn("Ignoring malformed event on booking-events topic");
            return;
        }

        if (!EVENT_BOOKING_CONFIRMED.equals(event.eventType())) {
            log.debug("Skipping non-target eventType={} eventId={} on booking-events topic", event.eventType(), event.eventId());
            return;
        }

        ProcessedEventId dedupKey = new ProcessedEventId(CONSUMER_NAME, event.eventId());
        if (processedEventRepository.existsById(dedupKey)) {
            log.info("Duplicate event detected and skipped: eventId={} type={}", event.eventId(), event.eventType());
            return;
        }

        try (MDC.MDCCloseable ignored = MDC.putCloseable(CORRELATION_ID_KEY,
                event.correlationId() != null ? event.correlationId() : event.eventId())) {
            BookingConfirmedEvent payload = objectMapper.treeToValue(event.payload(), BookingConfirmedEvent.class);
            userProfileService.recordBookingConfirmed(payload);
            processedEventRepository.save(new ProcessedEvent(CONSUMER_NAME, event.eventId(), event.eventType()));
            log.info("Successfully processed {} eventId={} userId={} pnr={}",
                    event.eventType(), event.eventId(), payload.userId(), payload.pnr());
        } catch (JsonProcessingException ex) {
            log.error("Failed to deserialize payload for eventId={} type={}", event.eventId(), event.eventType(), ex);
            throw new IllegalStateException("Malformed BookingConfirmed payload", ex);
        }
    }
}
