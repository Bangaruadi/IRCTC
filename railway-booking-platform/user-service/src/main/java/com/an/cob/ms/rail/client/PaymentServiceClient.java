package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.UserPaymentSummaryDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "payment-service", path = "/api/v1/payments/internal")
public interface PaymentServiceClient {

    @GetMapping("/user/{userId}/summary")
    UserPaymentSummaryDto getUserPaymentSummary(@PathVariable("userId") String userId);
}
