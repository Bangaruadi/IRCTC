package com.an.cob.ms.rail.controller;

import com.an.cob.ms.rail.dto.BillingProfileDto;
import com.an.cob.ms.rail.dto.UserPreferenceDto;
import com.an.cob.ms.rail.dto.ValidatePassengersRequest;
import com.an.cob.ms.rail.dto.ValidatePassengersResponse;
import com.an.cob.ms.rail.security.SecurityAuthorizationHelper;
import com.an.cob.ms.rail.service.UserProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users/internal")
@RequiredArgsConstructor
public class InternalUserController {

    private final UserProfileService userProfileService;
    private final SecurityAuthorizationHelper securityHelper;

    @PostMapping("/{userId}/passengers/validate")
    public ResponseEntity<ValidatePassengersResponse> validatePassengers(
            @PathVariable("userId") String userId,
            @RequestBody(required = false) ValidatePassengersRequest request,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.validatePassengers(userId, request));
    }

    @GetMapping("/{userId}/preferences")
    public ResponseEntity<UserPreferenceDto> getPreferences(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.getPreferences(userId));
    }

    @GetMapping("/{userId}/billing-profile")
    public ResponseEntity<BillingProfileDto> getBillingProfile(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.getBillingProfile(userId));
    }
}
