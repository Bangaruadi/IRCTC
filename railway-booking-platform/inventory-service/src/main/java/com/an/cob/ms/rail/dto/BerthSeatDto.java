package com.an.cob.ms.rail.dto;

import java.time.Instant;

public record BerthSeatDto(
        int seatNo,
        BerthType berthType,
        SeatStatus effectiveStatus,
        boolean selectable,
        Instant lockExpiresAt
) {}