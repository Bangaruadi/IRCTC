package com.an.cob.ms.rail.dto;

import java.util.List;

public record ValidatePassengersResponse(
        String userId,
        boolean userActive,
        String contactEmail,
        String contactMobile,
        List<PassengerResponse> validatedPassengers,
        List<String> missingPassengerIds
) {
}
