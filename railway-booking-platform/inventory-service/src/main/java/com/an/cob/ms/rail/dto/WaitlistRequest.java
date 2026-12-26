package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record WaitlistRequest(
        @NotBlank(message = "pnr is required")
        String pnr,

        @NotBlank(message = "bookingId is required")
        String bookingId,

        @NotBlank(message = "userId is required")
        String userId,

        String passengerId,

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
        QuotaType quota
) {}