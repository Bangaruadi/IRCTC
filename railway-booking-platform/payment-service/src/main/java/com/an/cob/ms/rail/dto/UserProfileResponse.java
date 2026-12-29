package com.an.cob.ms.rail.dto;

import java.time.Instant;
import java.time.LocalDate;

public record UserProfileResponse(
        String userId,
        String fullName,
        String email,
        String mobile,
        LocalDate dateOfBirth,
        String nationality,
        BirthPreference defaultBirthPreference,
        TravelClass defaultTravelClass,
        UserStatus status,
        int totalBookingsCount,
        LocalDate lastTravelDate,
        Instant createdAt,
        Instant updatedAt
) {

}