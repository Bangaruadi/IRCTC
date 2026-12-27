package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.PaymentInitiateRequest;
import com.an.cob.ms.rail.dto.PaymentInitiateResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Outbound Feign client to payment-service for synchronous payment order initiation
 * (returning gateway redirect URL) and payment status lookup.
 */
@FeignClient(name = "payment-service", path = "/api/v1/payments")
public interface PaymentClient {

    @PostMapping("/initiate")
    PaymentInitiateResponse initiatePayment(@RequestBody PaymentInitiateRequest request);

    @GetMapping("/{bookingId}/status")
    PaymentInitiateResponse getPaymentStatus(@PathVariable("bookingId") String bookingId);
}