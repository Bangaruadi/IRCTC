package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.*;


public record PassengerRequest(
        @NotBlank(message = "Passenger name is required")
        @Size(min = 2, max = 120, message = "Passenger name must be between 2 and 120 characters")
        String name,
        @Min(value = 1, message = "Age must be at least 1")
        @Max(value = 120, message = "Age must not exceed 120")
        int age,
        @NotNull(message = "Gender is required")
        Gender gender,
        BirthPreference birthPreference,
        IdType idType,
        @Size(max = 30, message = "ID number must not exceed 30 characters")
        String idNumber
) {
}
