package com.an.cob.ms.rail.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CreateBookingRequest(
        @NotBlank(message = "trainNo is required")
        String trainNo,
        @NotNull(message = "journeyDate is required")
        LocalDate journeyDate,
        @NotBlank(message = "fromStation is required")
        String fromStation,
        @NotBlank(message = "toStation is required")
        String toStation,
        @NotNull(message = "classCode is required")
        TravelClass classCode,
        @NotNull(message = "quota is required")
        QuotaType quota,
        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be greater than 0")
        BigDecimal amount,
        @NotEmpty(message = "At least one passenger is required")
        @Valid
        List<BookingPassengerDto> passengers,
        @NotEmpty(message = "At least one seat must be selected")
        @Valid
        List<SeatLockRequest.SeatSelection> seats
) {}