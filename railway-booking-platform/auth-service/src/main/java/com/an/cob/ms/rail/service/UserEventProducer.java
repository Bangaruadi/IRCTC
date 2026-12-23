package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.dto.DomainEvent;
import com.an.cob.ms.rail.dto.UserRegisterEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserEventProducer {

    public static final String EVENT_USER_REGISTERED = "UserRegistered";

    private static final String PRODUCER_NAME = "auth-service";
    private static final String CORRELATION_ID_KEY = "X-Corerelation-ID";

    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public void publishUserRegistered(String userId , String userName,String email,String mobile){
        String correlationId = resolveCorrelationId();

        UserRegisterEvent payload = new UserRegisterEvent(userId,userName,email,mobile, Instant.now());

        DomainEvent event = DomainEvent.of(
                EVENT_USER_REGISTERED,
                PRODUCER_NAME,
                correlationId,
                userId,
                objectMapper.valueToTree(payload)
        );

        eventPublisher.publishEvent(event);

    }

    private String resolveCorrelationId(){
        String mdcValue = MDC.get(CORRELATION_ID_KEY);

        return StringUtils.isNotBlank(mdcValue) ? mdcValue : UUID.randomUUID().toString();
    }
}
