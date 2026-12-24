package com.an.cob.ms.rail.dto;

import com.an.cob.ms.rail.entity.SavedPassenger;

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
    public static PassengerResponse from(SavedPassenger entity) {
        return new PassengerResponse(
                entity.getPassengerId(),
                entity.getUserId(),
                entity.getName(),
                entity.getAge(),
                entity.getGender(),
                entity.getBirthPreference(),
                entity.getIdType(),
                entity.getIdNumberMasked(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
