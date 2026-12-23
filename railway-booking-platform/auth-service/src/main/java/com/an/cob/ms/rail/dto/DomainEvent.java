package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record DomainEvent(
        String eventId,
        String eventType,
        int eventVersion,
        Instant occuredAt,
        String producer,
        String correlationId,
        String aggregationId,
        JsonNode payload) {

    public static DomainEvent of(
            String eventType,
            String producer,
            String correlationId,
            String aggregationId,
            JsonNode payload
    ) {
        return new DomainEvent(
                UUID.randomUUID().toString(),
                eventType,
                1,
                Instant.now(),
                producer,
                correlationId,
                aggregationId,
                payload
        );

    }
}
