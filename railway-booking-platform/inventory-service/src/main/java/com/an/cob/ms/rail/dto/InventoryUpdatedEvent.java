package com.an.cob.ms.rail.dto;

import java.time.Instant;
import java.time.LocalDate;

public record InventoryUpdatedEvent(
        String trainNo,
        LocalDate journeyDate,
        TravelClass travelClass,
        QuotaType quota,
        int availableSeats,
        int heldSeats,
        int bookedSeats,
        int waitlistCount,
        String reason,
        String bookingId,
        Instant occurredAt
) {}