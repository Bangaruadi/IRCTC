package com.an.cob.ms.rail.dto;

import java.time.LocalDate;
import java.util.List;

public record QuotaAvailabilityResponse(
        String trainNo,
        LocalDate journeyDate,
        TravelClass travelClass,
        List<AvailabilityDto> quotas
) {}