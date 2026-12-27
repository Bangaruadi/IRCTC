package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.config.BookingProperties;
import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.entity.OutboxEvent;
import com.an.cob.ms.rail.repository.OutboxEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Transactional Outbox relay: polls unpublished rows from (@code outbox_events}
 * and publishes (@link DomainEvent} envelopes to Kafka, marking (@code published_at}
 * once broker acknowledgement is received.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxEventPublisher {

    private static final long SEND_TIMEOUT_SECONDS = 5L;

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, DomainEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final BookingProperties bookingProperties;

    @Scheduled(fixedDelayString = "${app.booking.outbox-poll-ms:2000}")
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEvent> batch = outboxEventRepository.findByPublishedAtIsNullOrderByCreatedAtAsc(
                PageRequest.of(0, Math.max(1, bookingProperties.getOutboxBatchSize())));
        if (batch.isEmpty()) {
            return;
        }

        for (OutboxEvent outbox : batch) {
            try {
                DomainEvent domainEvent = objectMapper.readValue(outbox.getPayload(), DomainEvent.class);
                kafkaTemplate.send(outbox.getTopic(), outbox.getAggregateId(), domainEvent)
                        .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

                outbox.setPublishedAt(Instant.now());
                outboxEventRepository.save(outbox);

                log.info("[booking-service] Published outbox eventId={} type={} topic={} aggregateId={}",
                        outbox.getEventId(), outbox.getEventType(), outbox.getTopic(), outbox.getAggregateId());
            } catch (Exception ex) {
                outbox.setRetryCount(outbox.getRetryCount() + 1);
                outboxEventRepository.save(outbox);
                log.error("[booking-service] Failed to publish outbox eventId={} type={} attempt={}: {}",
                        outbox.getEventId(), outbox.getEventType(), outbox.getRetryCount(), ex.getMessage());
            }
        }
    }
}