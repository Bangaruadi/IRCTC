package com.an.cob.ms.rail.client;


import com.an.cob.ms.rail.dto.PassengerResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/*
 * to verify saved passenger ownership
 * */
@FeignClient(name = "user-service", path = "/api/v1/users")
public interface UserClient {

    @GetMapping("/{userId}/passengers")
    List<PassengerResponse> listPassengers(@PathVariable("userId") String userId);
}
