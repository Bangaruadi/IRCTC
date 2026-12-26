package com.an.cob.ms.rail.client;


import com.an.cob.ms.rail.dto.BookingStatusDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/*
* to verify booking status before seat confirmation
* */
@FeignClient(name = "booking-service",path = "/api/v1/bookings")
public interface BookingClient {

    @GetMapping("/{bookingId}")
    BookingStatusDto getBookingStatus(@PathVariable("bookingId") String bookingId);
}
