package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateTravelPreferencesRequest(
        @NotNull(message = "Default birth preference is required") BirthPreference defaultBirthPreference,
        @NotNull(message = "Default travel class is required") TravelClass defaultTravelClass
) {
}
