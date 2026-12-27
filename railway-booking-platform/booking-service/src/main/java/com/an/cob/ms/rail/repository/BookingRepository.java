package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.dto.BookingStatus;
import com.an.cob.ms.rail.entity.Booking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, String> {

    Optional<Booking> findByPnr(String pnr);

    Page<Booking> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    @Query("""
            SELECT b FROM Booking b
            WHERE b.userId = :userId
              AND (:status IS NULL OR b.status = :status)
              AND (:trainNo IS NULL OR b.trainNo = :trainNo)
              AND (:fromDate IS NULL OR b.journeyDate >= :fromDate)
              AND (:toDate IS NULL OR b.journeyDate <= :toDate)
            ORDER BY b.createdAt DESC
            """)
    Page<Booking> searchUserBookings(
            @Param("userId") String userId,
            @Param("status") BookingStatus status,
            @Param("trainNo") String trainNo,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);

    List<Booking> findByUserIdAndStatusAndJourneyDateGreaterThanEqualOrderByJourneyDateAsc(
            String userId, BookingStatus status, LocalDate fromDate);

    List<Booking> findByStatusAndExpiresAtBefore(BookingStatus status, Instant cutoff);

    boolean existsByPnr(String pnr);

    long countByUserId(String userId);

    long countByUserIdAndStatusAndJourneyDateGreaterThanEqual(
            String userId, BookingStatus status, LocalDate date);

    Optional<Booking> findTopByUserIdAndStatusOrderByCreatedAtDesc(String userId, BookingStatus status);
}