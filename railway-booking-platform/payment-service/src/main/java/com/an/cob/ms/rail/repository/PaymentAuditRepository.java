package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.PaymentAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentAuditRepository extends JpaRepository<PaymentAudit, String> {
    List<PaymentAudit> findByPaymentIdOrderByCreatedAtAsc(String paymentId);
}