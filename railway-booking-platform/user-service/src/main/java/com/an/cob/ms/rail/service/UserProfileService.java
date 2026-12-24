package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.client.DownstreamSummaryClientService;
import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.SavedPassenger;
import com.an.cob.ms.rail.entity.UserProfile;
import com.an.cob.ms.rail.exception.BusinessRuleException;
import com.an.cob.ms.rail.exception.ResourceNotFoundException;
import com.an.cob.ms.rail.kafka.UserEventProducer;
import com.an.cob.ms.rail.repository.SavedPassengerRepository;
import com.an.cob.ms.rail.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserProfileService {

    private final UserProfileRepository userProfileRepository;
    private final SavedPassengerRepository savedPassengerRepository;
    private final DownstreamSummaryClientService downstreamSummaryClientService;
    private final UserEventProducer userEventProducer;

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(String userId) {
        UserProfile profile = findProfileOrThrow(userId);
        return UserProfileResponse.from(profile);
    }

    @Transactional
    public UserProfileResponse updateProfile(String userId, UpdateProfileRequest request) {
        UserProfile profile = findProfileOrThrow(userId);
        if (!profile.isActive()) {
            throw new BusinessRuleException("Cannot update a deactivated user profile");
        }

        if (request.email() != null && !request.email().isBlank()) {
            String normalizedEmail = request.email().trim().toLowerCase();
            if (userProfileRepository.existsByEmailAndUserIdNot(normalizedEmail, userId)) {
                throw new BusinessRuleException("Email is already associated with another profile");
            }
            profile.setEmail(normalizedEmail);
        }

        if (request.mobile() != null && !request.mobile().isBlank()) {
            String normalizedMobile = request.mobile().trim();
            if (userProfileRepository.existsByMobileAndUserIdNot(normalizedMobile, userId)) {
                throw new BusinessRuleException("Mobile number is already associated with another profile");
            }
            profile.setMobile(normalizedMobile);
        }

        profile.setFullName(request.fullName().trim());
        profile.setDateOfBirth(request.dateOfBirth());
        profile.setNationality(request.nationality() != null ? request.nationality().trim() : null);

        if (request.defaultBirthPreference() != null) {
            profile.setDefaultBirthPreference(request.defaultBirthPreference());
        }
        if (request.defaultTravelClass() != null) {
            profile.setDefaultTravelClass(request.defaultTravelClass());
        }

        UserProfile saved = userProfileRepository.save(profile);
        userEventProducer.publishUserProfileUpdated(saved);
        return UserProfileResponse.from(saved);
    }

    @Transactional
    public UserProfileResponse deactivateAccount(String userId, DeactivateAccountRequest request) {
        UserProfile profile = findProfileOrThrow(userId);
        if (!profile.isActive()) {
            throw new BusinessRuleException("User account is already deactivated");
        }

        profile.setStatus(UserStatus.DEACTIVATED);
        UserProfile saved = userProfileRepository.save(profile);
        userEventProducer.publishUserAccountDeactivated(userId, request.reason().trim());
        return UserProfileResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public UserDashboardResponse getDashboard(String userId) {
        UserProfile profile = findProfileOrThrow(userId);
        long savedPassengerCount = savedPassengerRepository.countByUserId(userId);
        UserBookingHistorySummaryDto bookingSummary = downstreamSummaryClientService.fetchBookingSummary(userId);
        UserPaymentSummaryDto paymentSummary = downstreamSummaryClientService.fetchPaymentSummary(userId);

        return new UserDashboardResponse(
                UserProfileResponse.from(profile),
                savedPassengerCount,
                bookingSummary,
                paymentSummary
        );
    }

    @Transactional(readOnly = true)
    public UserPreferenceDto getPreferences(String userId) {
        UserProfile profile = findProfileOrThrow(userId);
        return new UserPreferenceDto(
                profile.getUserId(),
                profile.getDefaultBirthPreference(),
                profile.getDefaultTravelClass(),
                profile.isActive()
        );
    }

    @Transactional(readOnly = true)
    public BillingProfileDto getBillingProfile(String userId) {
        UserProfile profile = findProfileOrThrow(userId);
        return new BillingProfileDto(
                profile.getUserId(),
                profile.getFullName(),
                profile.getEmail(),
                profile.getMobile(),
                profile.isActive()
        );
    }

    @Transactional(readOnly = true)
    public ValidatePassengersResponse validatePassengers(String userId, ValidatePassengersRequest request) {
        UserProfile profile = findProfileOrThrow(userId);
        List<String> requestedIds = request == null || request.savedPassengerIds() == null
                ? List.of()
                : request.savedPassengerIds();

        List<SavedPassenger> found = requestedIds.isEmpty()
                ? List.of()
                : savedPassengerRepository.findByUserIdAndPassengerIdIn(userId, requestedIds);

        Set<String> foundIds = found.stream()
                .map(SavedPassenger::getPassengerId)
                .collect(Collectors.toSet());

        List<String> missingIds = requestedIds.stream()
                .filter(id -> !foundIds.contains(id))
                .toList();

        List<PassengerResponse> validatedResponses = found.stream()
                .map(PassengerResponse::from)
                .toList();

        return new ValidatePassengersResponse(
                profile.getUserId(),
                profile.isActive(),
                profile.getEmail(),
                profile.getMobile(),
                validatedResponses,
                missingIds
        );
    }

    /**
     * Triggered asynchronously by Kafka UserRegistered event from auth-service.
     * Idempotent: if profile already exists, skips creation safely.
     */
    @Transactional
    public void createProfileFromRegistration(UserRegisteredEvent event) {
        if (userProfileRepository.existsById(event.userId())) {
            log.info("Profile already exists for userId={}, skipping creation", event.userId());
            return;
        }

        UserProfile profile = UserProfile.builder()
                .userId(event.userId())
                .fullName(event.username())
                .email(event.email())
                .mobile(event.mobile())
                .defaultBirthPreference(BirthPreference.NO_PREFERENCE)
                .defaultTravelClass(TravelClass.AC_3A)
                .status(UserStatus.ACTIVE)
                .totalBookingsCount(0)
                .build();

        userProfileRepository.save(profile);
        log.info("Auto-created UserProfile for registered userId={}", event.userId());
    }

    /**
     * Triggered asynchronously by Kafka BookingConfirmed event from booking-service.
     */
    @Transactional
    public void recordBookingConfirmed(BookingConfirmedEvent event) {
        userProfileRepository.findById(event.userId()).ifPresentOrElse(
                profile -> {
                    profile.recordConfirmedBooking(event.journeyDate());
                    userProfileRepository.save(profile);
                    log.info("Updated travel stats for userId={} after BookingConfirmed pnr={} totalBookings={}",
                            event.userId(), event.pnr(), profile.getTotalBookingsCount());
                },
                () -> log.warn("Received BookingConfirmed for unknown userId={} bookingId={}",
                        event.userId(), event.bookingId())
        );
    }

    @Transactional
    public UserPreferenceDto updateTravelPreferences(String userId, UpdateTravelPreferencesRequest request) {
        UserProfile profile = findProfileOrThrow(userId);
        if (!profile.isActive()) {
            throw new BusinessRuleException("Cannot update preferences for a deactivated user profile");
        }
        profile.setDefaultBirthPreference(request.defaultBirthPreference());
        profile.setDefaultTravelClass(request.defaultTravelClass());
        UserProfile saved = userProfileRepository.save(profile);
        userEventProducer.publishUserProfileUpdated(saved);
        return new UserPreferenceDto(
                saved.getUserId(),
                saved.getDefaultBirthPreference(),
                saved.getDefaultTravelClass(),
                saved.isActive()
        );
    }

    @Transactional(readOnly = true)
    public UserBookingHistorySummaryDto getBookingHistorySummary(String userId) {
        findProfileOrThrow(userId); // ensures user exists
        return downstreamSummaryClientService.fetchBookingSummary(userId);
    }

    private UserProfile findProfileOrThrow(String userId) {
        return userProfileRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User profile not found for userId: " + userId));
    }
}
