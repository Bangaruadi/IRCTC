package com.an.cob.ms.rail.dto;

public record UserDashboardResponse(
        UserProfileResponse profile,
        long savedPassengerCount,
        UserBookingHistorySummaryDto bookingSummary,
        UserPaymentSummaryDto paymentSummary
) {
}
