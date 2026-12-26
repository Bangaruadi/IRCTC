package com.an.cob.ms.rail.dto;

import com.an.cob.ms.rail.entity.RouteStop;

import java.time.LocalTime;

public record RouteStopDto(
        int stopOrder,
        String stationCode,
        String stationName,
        LocalTime arrivalTime,
        LocalTime departureTime,
        int haltMinutes,
        int distanceKm,
        int dayOffset,
        String platform
) {
    public static RouteStopDto from(RouteStop stop, String stationName) {
        return new RouteStopDto(
                stop.getStopOrder(),
                stop.getStationCode(),
                stationName,
                stop.getArrivalTime(),
                stop.getDepartureTime(),
                stop.getHaltMinutes(),
                stop.getDistanceKm(),
                stop.getDayOffset(),
                stop.getPlatform()
        );
    }
}