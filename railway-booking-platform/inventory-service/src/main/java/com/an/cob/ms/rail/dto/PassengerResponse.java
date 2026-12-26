package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;

@JsonIgnoreProperties(ignoreUnknown = true)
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