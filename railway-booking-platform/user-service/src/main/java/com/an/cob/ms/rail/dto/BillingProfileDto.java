package com.an.cob.ms.rail.dto;

public record BillingProfileDto(
        String userId,
        String fullName,
        String email,
        String mobile,
        boolean active
) {
}
