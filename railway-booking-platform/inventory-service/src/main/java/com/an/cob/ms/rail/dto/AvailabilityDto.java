package com.an.cob.ms.rail.dto;

/**
 * Availability summary for a train/class/quota.
 * When Redis is unavailable (fail-open behavior), {@code accurate} is {@code false}
 * so the UI can warn the user that counts are sourced directly from DB without live L1 lock cache.
 */
public record AvailabilityDto(
        TravelClass travelClass,
        QuotaType quota,
        int availableSeats,
        int heldSeats,
        int waitlistCount,
        String statusLabel,
        boolean accurate
) {}