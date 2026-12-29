package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.BookingResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Outbound Feign client to booking-service to fetch the trusted fare amount,
 * userId, lockId, expiration time, and verify PENDING status before creating a payment order.
 */
@FeignClient(name = "booking-service", path = "/api/v1/bookings")
public interface BookingClient {

    @GetMapping("/{bookingId}")
    BookingResponse getBooking(@PathVariable("bookingId") String bookingId);
}