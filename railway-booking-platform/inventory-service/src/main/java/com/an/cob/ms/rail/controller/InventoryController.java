package com.an.cob.ms.rail.controller;

import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.security.SecurityAuthorizationHelper;
import com.an.cob.ms.rail.service.InventoryLockService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryLockService inventoryLockService;
    private final SecurityAuthorizationHelper securityHelper;

    @PostMapping("/lock")
    public ResponseEntity<SeatLockResponse> lockSeats(
            @Valid @RequestBody SeatLockRequest request,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(request.userId(), authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryLockService.lockSeats(request));
    }

    @DeleteMapping("/lock/{lockId}")
    public ResponseEntity<Void> releaseLock(@PathVariable("lockId") String lockId) {
        inventoryLockService.releaseLock(lockId, "MANUAL_RELEASE");
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/confirm/{lockId}")
    public ResponseEntity<SeatConfirmResponse> confirmLock(
            @PathVariable("lockId") String lockId,
            @RequestBody(required = false) SeatConfirmRequest request) {
        return ResponseEntity.ok(inventoryLockService.confirmLock(lockId, request));
    }

    @GetMapping("/{trainNo}/{date}/{travelClass}")
    public ResponseEntity<QuotaAvailabilityResponse> getQuotaAvailability(
            @PathVariable("trainNo") String trainNo,
            @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @PathVariable("travelClass") TravelClass travelClass) {
        return ResponseEntity.ok(inventoryLockService.getQuotaAvailability(trainNo, date, travelClass));
    }

    @GetMapping("/{trainNo}/{date}/coach-map")
    public ResponseEntity<CoachMapResponse> getCoachMap(
            @PathVariable("trainNo") String trainNo,
            @PathVariable("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(value = "from", required = false) String fromStation,
            @RequestParam(value = "to", required = false) String toStation) {
        return ResponseEntity.ok(inventoryLockService.getCoachMap(trainNo, date, fromStation, toStation));
    }

    @PostMapping("/waitlist")
    public ResponseEntity<WaitlistResponse> addToWaitlist(
            @Valid @RequestBody WaitlistRequest request,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(request.userId(), authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryLockService.addToWaitlist(request));
    }

    @GetMapping("/waitlist/{pnr}")
    public ResponseEntity<WaitlistResponse> getWaitlistPosition(@PathVariable("pnr") String pnr) {
        return ResponseEntity.ok(inventoryLockService.getWaitlistByPnr(pnr));
    }
}