package com.an.cob.ms.rail.dto;

import com.an.cob.ms.rail.entity.UserProfile;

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
    public static UserProfileResponse from(UserProfile entity) {
        return new UserProfileResponse(
                entity.getUserId(),
                entity.getFullName(),
                entity.getEmail(),
                entity.getMobile(),
                entity.getDateOfBirth(),
                entity.getNationality(),
                entity.getDefaultBirthPreference(),
                entity.getDefaultTravelClass(),
                entity.getStatus(),
                entity.getTotalBookingsCount(),
                entity.getLastTravelDate(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
