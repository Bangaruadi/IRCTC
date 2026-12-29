package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.config.PaymentProperties;
import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.entity.OutboxEvent;
import com.an.cob.ms.rail.repository.OutboxEventRepository;
import com.fasterxml.jackson.databind.JsonNode;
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
 * Transactional Outbox Relay: polls unpublished rows from {@code outbox_events}
 * and publishes them as {@link DomainEvent} envelopes to Kafka ({@code payment-events}).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxEventPublisher {

    private static final String PRODUCER_NAME = "payment-service";

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, DomainEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final PaymentProperties properties;

    @Scheduled(fixedDelayString = "${app.payment.outbox-poll-ms:2000}")
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEvent> batch = outboxEventRepository.findByPublishedAtIsNullOrderByCreatedAtAsc(
                PageRequest.of(0, properties.getOutboxBatchSize())
        );
        if (batch.isEmpty()) {
            return;
        }

        for (OutboxEvent row : batch) {
            try {
                JsonNode payloadNode = objectMapper.readTree(row.getPayload());
                DomainEvent domainEvent = new DomainEvent(
                        row.getEventId(),
                        row.getEventType(),
                        1,
                        row.getCreatedAt(),
                        PRODUCER_NAME,
                        row.getCorrelationId(),
                        row.getAggregateId(),
                        payloadNode
                );

                kafkaTemplate.send(row.getTopic(), row.getAggregateId(), domainEvent)
                        .get(5, TimeUnit.SECONDS);

                row.setPublishedAt(Instant.now());
                outboxEventRepository.save(row);

                log.info("[payment-service] Published outbox eventId={} type={} topic={} aggregateId={}",
                        row.getEventId(), row.getEventType(), row.getTopic(), row.getAggregateId());
            } catch (Exception ex) {
                log.error("[payment-service] Failed to publish outbox eventId={} type={}; will retry on next poll",
                        row.getEventId(), row.getEventType(), ex);
                break;
            }
        }
    }
}