package com.an.cob.ms.rail.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Coach-wise berth layout response for BookMyShow-style seat selection UI.
 * Seats that are HELD (by another user) or BOOKED for overlapping segments are marked non-selectable.
 */
public record CoachMapResponse(
        String trainNo,
        LocalDate journeyDate,
        String fromStation,
        String toStation,
        boolean accurate,
        List<CoachLayoutDto> coaches
) {}