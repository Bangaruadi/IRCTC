package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.*;

import java.time.LocalDate;

public record UpdateProfileRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
        String fullName,
        @Email(message = "Invalid email format")
        @Size(max = 255, message = "Email must not exceed 255 characters")
        String email,
        @Pattern(regexp = "^[+]?[0-9]{10,15}$", message = "Mobile must be 10 to 15 digits")
        String mobile,
        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,
        @Size(max = 50, message = "Nationality must not exceed 50 characters")
        String nationality,
        BirthPreference defaultBirthPreference,
        TravelClass defaultTravelClass
) {
}
