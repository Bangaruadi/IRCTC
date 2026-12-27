package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.SeatConfirmRequest;
import com.an.cob.ms.rail.dto.SeatConfirmResponse;
import com.an.cob.ms.rail.dto.SeatLockRequest;
import com.an.cob.ms.rail.dto.SeatLockResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Outbound Feign client to inventory-service for 5-minute atomic seat holds,
 * instant lock release, and final seat booking confirmation.
 */
@FeignClient(name = "inventory-service", path = "/api/v1/inventory")
public interface InventoryClient {

    @PostMapping("/lock")
    SeatLockResponse lockSeats(@RequestBody SeatLockRequest request);

    @DeleteMapping("/lock/{lockId}")
    void releaseLock(@PathVariable("lockId") String lockId);

    @PostMapping("/confirm/{lockId}")
    SeatConfirmResponse confirmLock(
            @PathVariable("lockId") String lockId,
            @RequestBody SeatConfirmRequest request);
}