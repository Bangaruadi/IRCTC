package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.dto.QuotaType;
import com.an.cob.ms.rail.dto.TravelClass;
import com.an.cob.ms.rail.entity.QuotaInventory;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;


public interface QuotaInventoryRepository extends JpaRepository<QuotaInventory, Long> {

    Optional<QuotaInventory> findByTrainNoAndJourneyDateAndTravelClassAndQuota(
            String trainNo, LocalDate journeyDate, TravelClass travelClass, QuotaType quota);

    List<QuotaInventory> findByTrainNoAndJourneyDateAndTravelClass(
            String trainNo, LocalDate journeyDate, TravelClass travelClass);

    List<QuotaInventory> findByTrainNoAndJourneyDate(String trainNo, LocalDate journeyDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("""
            SELECT q FROM QuotaInventory q
            WHERE q.trainNo = :trainNo
              AND q.journeyDate = :journeyDate
              AND q.travelClass = :travelClass
              AND q.quota = :quota
            """)
    Optional<QuotaInventory> findForUpdate(
            @Param("trainNo") String trainNo,
            @Param("journeyDate") LocalDate journeyDate,
            @Param("travelClass") TravelClass travelClass,
            @Param("quota") QuotaType quota);
}