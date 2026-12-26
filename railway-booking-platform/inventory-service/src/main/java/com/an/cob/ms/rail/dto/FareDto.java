package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;

public record FareDto(
        String trainNo,
        String fromStation,
        String toStation,
        int distanceKm,
        TravelClass travelClass,
        QuotaType quota,
        BigDecimal baseFare,
        BigDecimal reservationCharge,
        BigDecimal superfastCharge,
        BigDecimal tax,
        BigDecimal totalFare
) {}