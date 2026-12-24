package com.an.cob.ms.rail.dto;

public record UserPreferenceDto(
        String userId,
        BirthPreference defaultBirthPreference,
        TravelClass defaultTravelClass,
        boolean active
) {
}
