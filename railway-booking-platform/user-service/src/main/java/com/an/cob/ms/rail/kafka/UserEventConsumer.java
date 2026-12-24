package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.dto.UserRegisteredEvent;
import com.an.cob.ms.rail.entity.ProcessedEvent;
import com.an.cob.ms.rail.entity.ProcessedEventId;
import com.an.cob.ms.rail.repository.ProcessedEventRepository;
import com.an.cob.ms.rail.service.UserProfileService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consumes user lifecycle events from 'user-events' topic.
 * Handles 'UserRegistered' emitted by auth-service with idempotency protection.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UserEventConsumer {

    private static final String CONSUMER_NAME = "user-service-user-events";
    private static final String EVENT_USER_REGISTERED = "UserRegistered";
    private static final String CORRELATION_ID_KEY = "X-Correlation-Id";

    private final ProcessedEventRepository processedEventRepository;
    private final UserProfileService userProfileService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.topics.user-events:user-events}",
            groupId = "${spring.kafka.consumer.group-id:user-service}"
    )
    @Transactional
    public void onUserEvent(DomainEvent event) {
        if (event == null || event.eventId() == null || event.eventType() == null) {
            log.warn("Ignoring malformed event on user-events topic");
            return;
        }

        // Ignore events produced by user-service itself (e.g., UserProfileUpdated, UserAccountDeactivated)
        if (!EVENT_USER_REGISTERED.equals(event.eventType())) {
            log.debug("Skipping non-target eventType={} eventId={} on user-events topic", event.eventType(), event.eventId());
            return;
        }

        ProcessedEventId dedupKey = new ProcessedEventId(CONSUMER_NAME, event.eventId());
        if (processedEventRepository.existsById(dedupKey)) {
            log.info("Duplicate event detected and skipped: eventId={} type={}", event.eventId(), event.eventType());
            return;
        }

        try (MDC.MDCCloseable ignored = MDC.putCloseable(CORRELATION_ID_KEY,
                event.correlationId() != null ? event.correlationId() : event.eventId())) {
            UserRegisteredEvent payload = objectMapper.treeToValue(event.payload(), UserRegisteredEvent.class);
            userProfileService.createProfileFromRegistration(payload);
            processedEventRepository.save(new ProcessedEvent(CONSUMER_NAME, event.eventId(), event.eventType()));
            log.info("Successfully processed {} eventId={} userId={}",
                    event.eventType(), event.eventId(), payload.userId());
        } catch (JsonProcessingException ex) {
            log.error("Failed to deserialize payload for eventId={} type={}", event.eventId(), event.eventType(), ex);
            throw new IllegalStateException("Malformed UserRegistered payload", ex);
        }
    }
}
