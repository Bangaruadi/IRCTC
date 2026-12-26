package com.an.cob.ms.rail.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record TrainSearchItemDto(
        String trainNo,
        String trainName,
        String trainType,
        String fromStation,
        String toStation,
        LocalDate journeyDate,
        LocalTime departureTime,
        LocalTime arrivalTime,
        int durationMinutes,
        int distanceKm,
        List<AvailabilityDto> availabilities
) {}