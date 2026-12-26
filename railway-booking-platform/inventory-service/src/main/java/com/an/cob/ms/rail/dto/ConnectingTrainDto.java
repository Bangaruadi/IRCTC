package com.an.cob.ms.rail.dto;

import java.time.LocalTime;

public record ConnectingTrainDto(
        String trainNo,
        String trainName,
        String trainType,
        String fromStation,
        String toStation,
        LocalTime departureTime,
        LocalTime arrivalTime,
        int durationMinutes,
        int distanceKm,
        int runningDaysMask
) {}