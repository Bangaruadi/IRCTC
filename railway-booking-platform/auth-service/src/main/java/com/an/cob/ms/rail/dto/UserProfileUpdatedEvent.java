package com.an.cob.ms.rail.dto;

import java.time.Instant;

public record UserProfileUpdatedEvent(
        String userId,
        String fullName,
        String email,
        String mobile,
        String defaultBerthPreference,
        String defaultTravelClass,
        Instant updatedAt
) {
}
