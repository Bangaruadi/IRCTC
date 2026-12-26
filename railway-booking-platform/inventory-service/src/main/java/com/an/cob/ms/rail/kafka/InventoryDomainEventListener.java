package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.DomainEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Publishes inventory domain events to Kafka only AFTER the database transaction commits,
 * preventing ghost events when an optimistic lock failure or rollback occurs.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InventoryDomainEventListener {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.kafka.topics.inventory-events:inventory-events}")
    private String inventoryEventsTopic;

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT,
            fallbackExecution = true
    )
    public void handleDomainEvent(DomainEvent event) {
        if (event == null) {
            return;
        }

        String partitionKey = event.aggregationId();

        kafkaTemplate.send(inventoryEventsTopic, partitionKey, event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error(
                                "[inventory-service] Failed to publish Kafka event eventId={} type={} topic={}",
                                event.eventId(),
                                event.eventType(),
                                inventoryEventsTopic,
                                ex
                        );
                        return;
                    }

                    log.info(
                            "[inventory-service] Published Kafka event eventId={} type={} key={} topic={}",
                            event.eventId(),
                            event.eventType(),
                            partitionKey,
                            inventoryEventsTopic
                    );
                });
    }
}