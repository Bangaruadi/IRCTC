package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.DomainEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Log4j2
public class EventListener {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${app.kafka.topics.user-events:user-events}")
    private String userEventsTopic;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void handleDomainEvent(DomainEvent event) {
        if (event == null) {
            return;
        }

        String userId = event.aggregationId();

        kafkaTemplate.send(userEventsTopic, userId, event)
                .whenComplete((result, exception) -> {
                    if (exception != null) {
                        log.error("Failed to publish kafka event eventId = {} userId = {} topic = {}",
                                event.eventId(), userId, userEventsTopic, exception);
                        return;
                    }

                    log.info("Published event eventId = {} userId = {} topic = {}",
                            event.eventId(), userId, userEventsTopic);
                });
    }
}
