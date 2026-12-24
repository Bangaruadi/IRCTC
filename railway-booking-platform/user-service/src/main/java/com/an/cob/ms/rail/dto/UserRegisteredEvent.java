package com.an.cob.ms.rail.dto;

import java.time.Instant;

public record UserRegisteredEvent(
        String userId,
        String username,
        String email,
        String mobile,
        Instant registeredAt
) {
}
