package com.an.cob.ms.rail.controller;

import com.an.cob.ms.rail.dto.PassengerRequest;
import com.an.cob.ms.rail.dto.PassengerResponse;
import com.an.cob.ms.rail.security.SecurityAuthorizationHelper;
import com.an.cob.ms.rail.service.SavedPassengerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users/{userId}/passengers")
@RequiredArgsConstructor
public class SavedPassengerController {

    private final SavedPassengerService savedPassengerService;
    private final SecurityAuthorizationHelper securityHelper;

    @GetMapping
    public ResponseEntity<List<PassengerResponse>> listPassengers(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(savedPassengerService.listPassengers(userId));
    }

    @PostMapping
    public ResponseEntity<PassengerResponse> addPassenger(
            @PathVariable("userId") String userId,
            @Valid @RequestBody PassengerRequest request,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(savedPassengerService.addPassenger(userId, request));
    }

    @PutMapping("/{passengerId}")
    public ResponseEntity<PassengerResponse> updatePassenger(
            @PathVariable("userId") String userId,
            @PathVariable("passengerId") String passengerId,
            @Valid @RequestBody PassengerRequest request,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(savedPassengerService.updatePassenger(userId, passengerId, request));
    }

    @DeleteMapping("/{passengerId}")
    public ResponseEntity<Void> deletePassenger(
            @PathVariable("userId") String userId,
            @PathVariable("passengerId") String passengerId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        savedPassengerService.deletePassenger(userId, passengerId);
        return ResponseEntity.noContent().build();
    }
}
