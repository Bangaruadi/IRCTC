package com.an.cob.ms.rail.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Mirrors user-service GET /api/v1/users/{userId} response for receipt contact details.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserProfileDto(
        String userId,
        String email,
        String mobile,
        String fullName
) {}