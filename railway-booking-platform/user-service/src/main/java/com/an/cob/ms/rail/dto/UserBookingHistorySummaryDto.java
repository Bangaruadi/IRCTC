package com.an.cob.ms.rail.dto;

import java.time.LocalDate;

public record UserBookingHistorySummaryDto(
        String userId,
        long totalBookings,
        long upcomingBookings,
        String lastPnr,
        LocalDate lastJourneyDate,
        boolean degraded
) {
    public static UserBookingHistorySummaryDto unavailable(String userId) {
        return new UserBookingHistorySummaryDto(userId, 0, 0, null, null, true);
    }
}
