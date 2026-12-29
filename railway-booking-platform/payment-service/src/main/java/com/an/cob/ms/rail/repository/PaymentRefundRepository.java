package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.PaymentRefund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, String> {
    List<PaymentRefund> findByPaymentIdOrderByInitiatedAtDesc(String paymentId);
}