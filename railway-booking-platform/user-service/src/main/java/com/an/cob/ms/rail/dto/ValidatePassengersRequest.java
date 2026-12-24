package com.an.cob.ms.rail.dto;

import java.util.List;

public record ValidatePassengersRequest(
        List<String> savedPassengerIds
) {
}
