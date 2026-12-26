package com.an.cob.ms.rail.repository;


import com.an.cob.ms.rail.dto.QuotaType;
import com.an.cob.ms.rail.dto.SeatStatus;
import com.an.cob.ms.rail.dto.TravelClass;
import com.an.cob.ms.rail.entity.SeatAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SeatAllocationRepository extends JpaRepository<SeatAllocation, Long> {

    Optional<SeatAllocation> findByTrainNoAndJourneyDateAndCoachAndSeatNo(
            String trainNo, LocalDate journeyDate, String coach, int seatNo);

    List<SeatAllocation> findByTrainNoAndJourneyDateAndTravelClassAndQuotaOrderByCoachAscSeatNoAsc(
            String trainNo, LocalDate journeyDate, TravelClass travelClass, QuotaType quota);

    List<SeatAllocation> findByTrainNoAndJourneyDateOrderByCoachAscSeatNoAsc(
            String trainNo, LocalDate journeyDate);

    List<SeatAllocation> findByLockId(String lockId);

    List<SeatAllocation> findByActiveBookingId(String activeBookingId);

    List<SeatAllocation> findByStatusAndLockExpiresAtBefore(SeatStatus status, Instant cutoff);
}