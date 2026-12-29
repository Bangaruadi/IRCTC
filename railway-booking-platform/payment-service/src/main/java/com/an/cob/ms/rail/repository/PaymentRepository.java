package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.dto.PaymentStatus;
import com.an.cob.ms.rail.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, String> {
    Optional<Payment> findTopByBookingIdOrderByCreatedAtDesc(String bookingId);
    List<Payment> findByBookingIdAndStatusIn(String bookingId, Collection<PaymentStatus> statuses);
    Optional<Payment> findByProviderOrderId(String providerOrderId);
    Page<Payment> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);
    List<Payment> findByStatusAndUpdatedAtBefore(PaymentStatus status, Instant cutoff);
    List<Payment> findByCreatedAtBetween(Instant start, Instant end);
    long countByUserIdAndStatus(String userId, PaymentStatus status);

    @Query("SELECT COALESCE(SUM(p.totalAmount), 0) FROM Payment p WHERE p.userId = :userId AND p.status = :status")
    BigDecimal sumTotalAmountByUserIdAndStatus(@Param("userId") String userId, @Param("status") PaymentStatus status);

    @Query("SELECT MAX(p.paidAt) FROM Payment p WHERE p.userId = :userId AND p.status = :status")
    Instant findLastPaidAtByUserIdAndStatus(@Param("userId") String userId, @Param("status") PaymentStatus status);
}