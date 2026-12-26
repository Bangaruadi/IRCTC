package com.an.cob.ms.rail.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record SeatConfirmRequest(
        String bookingId
) {}
