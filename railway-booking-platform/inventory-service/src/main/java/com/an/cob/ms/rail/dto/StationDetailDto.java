package com.an.cob.ms.rail.dto;

import java.time.LocalTime;
import java.util.List;

public record StationDetailDto(
        String stationCode,
        String name,
        String city,
        String state,
        String zone,
        List<HaltingTrainSummary> haltingTrains
) {
    public record HaltingTrainSummary(
            String trainNo,
            String trainName,
            String trainType,
            LocalTime arrivalTime,
            LocalTime departureTime,
            int haltMinutes,
            String platform
    ) {}
}