package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, String> {
    List<PaymentTransaction> findByPaymentIdOrderByCreatedAtDesc(String paymentId);
    Optional<PaymentTransaction> findByProviderTransactionId(String providerTransactionId);
}