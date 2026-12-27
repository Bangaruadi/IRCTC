package com.an.cob.ms.rail.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record SeatLockRequest(
        @NotBlank(message = "bookingId is required")
        String bookingId,

        @NotBlank(message = "userId is required")
        String userId,

        @NotBlank(message = "trainNo is required")
        String trainNo,

        @NotNull(message = "journeyDate is required")
        LocalDate journeyDate,

        @NotBlank(message = "fromStation is required")
        String fromStation,

        @NotBlank(message = "toStation is required")
        String toStation,

        @NotNull(message = "travelClass is required")
        TravelClass travelClass,

        @NotNull(message = "quota is required")
        QuotaType quota,

        /**
         * Optional saved passenger IDs verified against user-service to prevent IDOR.
         */
        List<String> passengerIds,

        /**
         * Specific seats chosen by the user (BookMyShow-style seat selection).
         */
        @NotEmpty(message = "At least one seat must be selected")
        @Valid
        List<SeatSelection> seats
) {
    public record SeatSelection(
            @NotBlank(message = "coach is required")
            String coach,

            @Min(value = 1, message = "seatNo must be >= 1")
            int seatNo
    ) {}
}