package com.an.cob.ms.rail.dto;

import java.util.List;

public record TrainDetailDto(
        String trainNo,
        String name,
        String trainType,
        String sourceStationCode,
        String destinationStationCode,
        int runningDaysMask,
        boolean active,
        List<RouteStopDto> route
) {}