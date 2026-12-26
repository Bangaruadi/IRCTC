package com.an.cob.ms.rail.dto;

import java.util.List;

public record CoachLayoutDto(
        String coach,
        TravelClass travelClass,
        QuotaType quota,
        int totalSeats,
        int availableSeats,
        List<BerthSeatDto> seats
) {}