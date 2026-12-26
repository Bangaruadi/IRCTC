package com.an.cob.ms.rail.dto;

import com.an.cob.ms.rail.entity.Station;

public record StationDto(
        String stationCode,
        String name,
        String city,
        String state,
        String zone
) {
    public static StationDto from(Station station) {
        return new StationDto(
                station.getStationCode(),
                station.getName(),
                station.getCity(),
                station.getState(),
                station.getZone()
        );
    }
}