package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.dto.UserAccountDeactivatedEvent;
import com.an.cob.ms.rail.dto.UserProfileUpdatedEvent;
import com.an.cob.ms.rail.entity.ProcessedEvent;
import com.an.cob.ms.rail.entity.ProcessedEventId;
import com.an.cob.ms.rail.repository.ProcessedEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserEventConsumer {

    private static final String CONSUMER_NAME = "auth-service-user-events";
    private static final String EVENT_USER_PROFILE_UPDATED = "UserProfileUpdated";
    private static final String EVENT_USER_ACCOUNT_DEACTIVATED = "UserAccountDeactivated";
    private static final String CORRELATION_ID_KEY = "X-Correlation-ID";

    private final ProcessedEventRepository processedEventRepository;
    private final AuthService authService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
        topics = "${app.kafka.topics.user-events:user-events}",
        groupId = "${spring.kafka.consumer.group-id:auth-service}"
    )
    @Transactional
    public void onUserEvent(DomainEvent event) {
        if (event == null || event.eventId() == null || event.eventType() == null) {
            log.warn("Ignoring malformed event on user-events topic");
            return;
        }

        boolean isProfileUpdated = EVENT_USER_PROFILE_UPDATED.equals(event.eventType());
        boolean isAccountDeactivated = EVENT_USER_ACCOUNT_DEACTIVATED.equals(event.eventType());

        if (!isProfileUpdated && !isAccountDeactivated) {
            log.debug("Skipping non-target event-type={} (eventId={}) on user-events",
                event.eventType(), event.eventId());
            return;
        }

        ProcessedEventId dedupKey = new ProcessedEventId(CONSUMER_NAME, event.eventId());
        if (processedEventRepository.existsById(dedupKey)) {
            log.info("Duplicate event detected and skipped: eventId={} type={}",
                event.eventId(), event.eventType());
            return;
        }

        String correlationId = (event.correlationId() != null && !event.correlationId().isBlank())
            ? event.correlationId()
            : event.eventId();

        try (MDC.MDCCloseable ignored = MDC.putCloseable(CORRELATION_ID_KEY, correlationId)) {
            if (isProfileUpdated) {
                UserProfileUpdatedEvent payload =
                    objectMapper.treeToValue(event.payload(), UserProfileUpdatedEvent.class);
                authService.syncUserProfileUpdated(payload);
            } else {
                UserAccountDeactivatedEvent payload =
                    objectMapper.treeToValue(event.payload(), UserAccountDeactivatedEvent.class);
                authService.deactivateAccountFromEvent(payload);
            }

            processedEventRepository.save(
                new ProcessedEvent(CONSUMER_NAME, event.eventId(), event.eventType())
            );
            log.info("Successfully processed eventId={} type={} aggregateId={}",
                event.eventId(), event.eventType(), event.aggregationId());
        } catch (JsonProcessingException ex) {
            log.error("Failed to deserialize payload for eventId={} type={}",
                event.eventId(), event.eventType(), ex);
            throw new IllegalArgumentException("Malformed " + event.eventType() + " payload", ex);
        }
    }
}
