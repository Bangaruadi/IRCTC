package com.an.cob.ms.rail.controller;

import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.security.SecurityAuthorizationHelper;
import com.an.cob.ms.rail.service.UserProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserProfileController {

    private final UserProfileService userProfileService;
    private final SecurityAuthorizationHelper securityHelper;

    @GetMapping("/{userId}")
    public ResponseEntity<UserProfileResponse> getProfile(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.getProfile(userId));
    }

    @PutMapping("/{userId}")
    public ResponseEntity<UserProfileResponse> updateProfile(
            @PathVariable("userId") String userId,
            @Valid @RequestBody UpdateProfileRequest request,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.updateProfile(userId, request));
    }

    @PostMapping("/{userId}/deactivate")
    public ResponseEntity<UserProfileResponse> deactivateAccount(
            @PathVariable("userId") String userId,
            @Valid @RequestBody DeactivateAccountRequest request,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.deactivateAccount(userId, request));
    }

    @GetMapping("/{userId}/dashboard")
    public ResponseEntity<UserDashboardResponse> getDashboard(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.getDashboard(userId));
    }

    @GetMapping("/{userId}/travel-preferences")
    public ResponseEntity<UserPreferenceDto> getTravelPreferences(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.getPreferences(userId));
    }

    @PutMapping("/{userId}/travel-preferences")
    public ResponseEntity<UserPreferenceDto> updateTravelPreferences(
            @PathVariable("userId") String userId,
            @Valid @RequestBody UpdateTravelPreferencesRequest request,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.updateTravelPreferences(userId, request));
    }

    @GetMapping("/{userId}/booking-history-summary")
    public ResponseEntity<UserBookingHistorySummaryDto> getBookingHistorySummary(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(userProfileService.getBookingHistorySummary(userId));
    }
}
