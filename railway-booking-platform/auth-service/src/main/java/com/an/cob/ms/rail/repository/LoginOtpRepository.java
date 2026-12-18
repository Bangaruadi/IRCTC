package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.LoginOtp;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface LoginOtpRepository extends JpaRepository<LoginOtp, Long> {

    Optional<LoginOtp> findFirstByMobileAndConsumedFalseOrderByCreatedAtDesc(String mobile);

    long countByMobileAndCreatedAtAfter(String mobile, Instant createdAt);

    void deleteByExpiresAtBefore(Instant instant);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update LoginOtp o set o.consumed = true where o.mobile = :mobile and o.consumed = false")
    void consumeActiveOtps(@Param("mobile") String mobile);
}