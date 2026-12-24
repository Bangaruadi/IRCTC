package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.dto.UserAccountDeactivatedEvent;
import com.an.cob.ms.rail.dto.UserProfileUpdatedEvent;
import com.an.cob.ms.rail.entity.UserProfile;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserEventProducer {

    public static final String EVENT_USER_PROFILE_UPDATED = "UserProfileUpdated";
    public static final String EVENT_USER_ACCOUNT_DEACTIVATED = "UserAccountDeactivated";

    private static final String PRODUCER_NAME = "user-service";
    private static final String CORRELATION_ID_KEY = "X-Correlation-Id";

    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public void publishUserProfileUpdated(UserProfile profile) {
        String correlationId = resolveCorrelationId();

        UserProfileUpdatedEvent payload = new UserProfileUpdatedEvent(
                profile.getUserId(),
                profile.getFullName(),
                profile.getEmail(),
                profile.getMobile(),
                profile.getDefaultBirthPreference().name(),
                profile.getDefaultTravelClass().name(),
                Instant.now()
        );

        DomainEvent event = DomainEvent.of(
                EVENT_USER_PROFILE_UPDATED,
                PRODUCER_NAME,
                correlationId,
                profile.getUserId(),
                objectMapper.valueToTree(payload)
        );

        eventPublisher.publishEvent(event);
    }

    public void publishUserAccountDeactivated(String userId, String reason) {
        String correlationId = resolveCorrelationId();

        UserAccountDeactivatedEvent payload = new UserAccountDeactivatedEvent(
                userId,
                reason,
                Instant.now()
        );

        DomainEvent event = DomainEvent.of(
                EVENT_USER_ACCOUNT_DEACTIVATED,
                PRODUCER_NAME,
                correlationId,
                userId,
                objectMapper.valueToTree(payload)
        );

        eventPublisher.publishEvent(event);
    }

    private String resolveCorrelationId() {
        String mdcValue = MDC.get(CORRELATION_ID_KEY);

        return StringUtils.isNotBlank(mdcValue) ? mdcValue : UUID.randomUUID().toString();
    }
}
