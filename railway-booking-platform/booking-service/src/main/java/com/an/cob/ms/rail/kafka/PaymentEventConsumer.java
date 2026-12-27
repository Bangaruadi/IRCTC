package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.dto.PaymentFailedEvent;
import com.an.cob.ms.rail.dto.PaymentSuccessEvent;
import com.an.cob.ms.rail.entity.ProcessedEvent;
import com.an.cob.ms.rail.entity.ProcessedEventId;
import com.an.cob.ms.rail.repository.ProcessedEventRepository;
import com.an.cob.ms.rail.service.BookingService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes (@code PaymentSuccess} and (@code PaymentFailed} events from (@code payment-events}
 * with idempotent (@link ProcessedEvent} deduplication.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentEventConsumer {

    private static final String CONSUMER_NAME = "booking-service-payment-events";
    private static final String EVENT_PAYMENT_SUCCESS = "PaymentSuccess";
    private static final String EVENT_PAYMENT_FAILED = "PaymentFailed";
    private static final String CORRELATION_ID_KEY = "X-Correlation-ID";

    private final ProcessedEventRepository processedEventRepository;
    private final BookingService bookingService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.topics.payment-events:payment-events}",
            groupId = "${spring.kafka.consumer.group-id:booking-service}")
    public void onPaymentEvent(DomainEvent event) {
        if (event == null || event.eventId() == null || event.eventType() == null) {
            log.warn("[booking-service] Ignoring malformed event on payment-events topic");
            return;
        }
        if (!EVENT_PAYMENT_SUCCESS.equals(event.eventType())
                && !EVENT_PAYMENT_FAILED.equals(event.eventType())) {
            log.debug("[booking-service] Skipping non-target eventType={} eventId={} on payment-events",
                    event.eventType(), event.eventId());
            return;
        }

        ProcessedEventId dedupKey = new ProcessedEventId(CONSUMER_NAME, event.eventId());
        if (processedEventRepository.existsById(dedupKey)) {
            log.info("[booking-service] Duplicate payment event skipped: eventId={} type={}",
                    event.eventId(), event.eventType());
            return;
        }

        try (MDC.MDCCloseable ignored = MDC.putCloseable(
                CORRELATION_ID_KEY,
                event.correlationId() != null ? event.correlationId() : event.eventId())) {
            if (EVENT_PAYMENT_SUCCESS.equals(event.eventType())) {
                PaymentSuccessEvent payload = objectMapper.treeToValue(
                        event.payload(), PaymentSuccessEvent.class);
                bookingService.handlePaymentSuccess(payload);
            } else {
                PaymentFailedEvent payload = objectMapper.treeToValue(
                        event.payload(), PaymentFailedEvent.class);
                bookingService.handlePaymentFailed(payload);
            }

            processedEventRepository.save(
                    new ProcessedEvent(CONSUMER_NAME, event.eventId(), event.eventType()));

            log.info("[booking-service] Processed {} eventId={} aggregateId={}",
                    event.eventType(), event.eventId(), event.aggregationId());
        } catch (JsonProcessingException ex) {
            log.error("[booking-service] Failed to deserialize {} payload eventId={}",
                    event.eventType(), event.eventId(), ex);
            throw new IllegalStateException("Malformed " + event.eventType() + " payload", ex);
        }
    }
}