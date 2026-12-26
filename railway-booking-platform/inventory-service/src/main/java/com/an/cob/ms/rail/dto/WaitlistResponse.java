package com.an.cob.ms.rail.dto;

import com.an.cob.ms.rail.entity.Waitlist;

import java.time.Instant;
import java.time.LocalDate;

public record WaitlistResponse(
        String pnr,
        String bookingId,
        String userId,
        String passengerId,
        String trainNo,
        LocalDate journeyDate,
        String fromStation,
        String toStation,
        TravelClass travelClass,
        QuotaType quota,
        int waitlistPosition,
        WaitlistStatus status,
        Instant createdAt
) {
    public static WaitlistResponse from(Waitlist entity) {
        return new WaitlistResponse(
                entity.getPnr(),
                entity.getBookingId(),
                entity.getUserId(),
                entity.getPassengerId(),
                entity.getTrainNo(),
                entity.getJourneyDate(),
                entity.getFromStation(),
                entity.getToStation(),
                entity.getTravelClass(),
                entity.getQuota(),
                entity.getWaitlistPosition(),
                entity.getStatus(),
                entity.getCreatedAt()
        );
    }
}