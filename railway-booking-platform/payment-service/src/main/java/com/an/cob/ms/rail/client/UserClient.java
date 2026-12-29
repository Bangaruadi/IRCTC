package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.PassengerResponse;
import com.an.cob.ms.rail.dto.UserProfileResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * Outbound Feign client to user-service to retrieve registered user contact details
 * and passenger directory metadata for payment receipts.
 */
@FeignClient(name = "user-service", path = "/api/v1/users")
public interface UserClient {

    @GetMapping("/{userId}/passengers")
    List<PassengerResponse> listPassengers(@PathVariable("userId") String userId);

    @GetMapping("/{userId}")
    UserProfileResponse getProfile(@PathVariable("userId") String userId);
}