package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.UserBookingHistorySummaryDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "booking-service", path = "/api/v1/bookings/internal")
public interface BookingServiceClient {

    @GetMapping("/user/{userId}/summary")
    UserBookingHistorySummaryDto getUserBookingSummary(@PathVariable("userId") String userId);
}
