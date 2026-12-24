package com.an.cob.ms.rail.dto;

import java.time.Instant;

public record UserAccountDeactivatedEvent(
        String userId,
        String reason,
        Instant deactivatedAt
) {
}
