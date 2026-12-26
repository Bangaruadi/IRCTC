package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.dto.QuotaType;
import com.an.cob.ms.rail.dto.TravelClass;
import com.an.cob.ms.rail.dto.WaitlistStatus;
import com.an.cob.ms.rail.entity.Waitlist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WaitlistRepository extends JpaRepository<Waitlist, Long> {

    Optional<Waitlist> findByPnr(String pnr);

    @Query("""
            SELECT COALESCE(MAX(w.waitlistPosition), 0) FROM Waitlist w
            WHERE w.trainNo = :trainNo
              AND w.journeyDate = :journeyDate
              AND w.travelClass = :travelClass
              AND w.quota = :quota
            """)
    int findMaxPosition(
            @Param("trainNo") String trainNo,
            @Param("journeyDate") LocalDate journeyDate,
            @Param("travelClass") TravelClass travelClass,
            @Param("quota") QuotaType quota);

    List<Waitlist> findByTrainNoAndJourneyDateAndTravelClassAndQuotaAndStatusOrderByWaitlistPositionAsc(
            String trainNo, LocalDate journeyDate, TravelClass travelClass, QuotaType quota, WaitlistStatus status);
}