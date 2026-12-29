package com.an.cob.ms.rail.dto;

import java.time.Instant;

public record PassengerResponse(
        String passengerId,
        String userId,
        String name,
        int age,
        Gender gender,
        BirthPreference birthPreference,
        IdType idType,
        String idNumberMasked,
        Instant createdAt,
        Instant updatedAt
) {
}