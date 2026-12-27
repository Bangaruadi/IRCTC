package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record BookingPassengerDto(
        /**
         * Saved passenger ID from user-service (verified against GET /api/v1/users/{userId}/passengers).
         */
        String passengerId,
        @NotBlank(message = "Passenger name is required")
        String name,
        @Min(value = 1, message = "Passenger age must be >= 1")
        @Max(value = 125, message = "Passenger age must be <= 125")
        int age,
        @NotNull(message = "Passenger gender is required")
        Gender gender,
        BirthPreference berthPreference,
        /**
         * Populated in responses with assigned coach-seat label (e.g., B1-12).
         */
        String seatNo,
        /**
         * Per-passenger booking status (CNF / RAC / WL / CANCELLED).
         */
        PassengerBookingStatus passengerStatus
) {
    public BookingPassengerDto(
            String passengerId,
            String name,
            int age,
            Gender gender,
            BirthPreference berthPreference,
            String seatNo) {
        this(passengerId, name, age, gender, berthPreference, seatNo, PassengerBookingStatus.CNF);
    }
}