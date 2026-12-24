package com.an.cob.ms.rail.service;

import java.util.List;

import com.an.cob.ms.rail.dto.BirthPreference;
import com.an.cob.ms.rail.dto.PassengerRequest;
import com.an.cob.ms.rail.dto.PassengerResponse;
import com.an.cob.ms.rail.entity.SavedPassenger;
import com.an.cob.ms.rail.entity.UserProfile;
import com.an.cob.ms.rail.exception.BusinessRuleException;
import com.an.cob.ms.rail.exception.ResourceNotFoundException;
import com.an.cob.ms.rail.repository.SavedPassengerRepository;
import com.an.cob.ms.rail.repository.UserProfileRepository;
import com.an.cob.ms.rail.security.SecurityAuthorizationHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SavedPassengerService {

    private static final int MAX_SAVED_PASSENGERS_PER_USER = 20;

    private final UserProfileRepository userProfileRepository;
    private final SavedPassengerRepository savedPassengerRepository;
    private final SecurityAuthorizationHelper securityAuthorizationHelper;

    @Transactional(readOnly = true)
    public List<PassengerResponse> listPassengers(String userId) {
        assertProfileExists(userId);
        return savedPassengerRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(PassengerResponse::from)
                .toList();
    }

    @Transactional
    public PassengerResponse addPassenger(String userId, PassengerRequest request) {
        UserProfile profile = assertActiveProfile(userId);
        long currentCount = savedPassengerRepository.countByUserId(profile.getUserId());
        if (currentCount >= MAX_SAVED_PASSENGERS_PER_USER) {
            throw new BusinessRuleException(
                    "Maximum limit of " + MAX_SAVED_PASSENGERS_PER_USER + " saved passengers reached");
        }

        SavedPassenger passenger = SavedPassenger.builder()
                .userId(userId)
                .name(request.name().trim())
                .age(request.age())
                .gender(request.gender())
                .birthPreference(request.birthPreference() != null
                        ? request.birthPreference()
                        : BirthPreference.NO_PREFERENCE)
                .idType(request.idType())
                .idNumberMasked(securityAuthorizationHelper.maskIdNumber(request.idNumber()))
                .build();

        return PassengerResponse.from(savedPassengerRepository.save(passenger));
    }

    @Transactional
    public PassengerResponse updatePassenger(String userId, String passengerId, PassengerRequest request) {
        assertActiveProfile(userId);

        SavedPassenger passenger = savedPassengerRepository.findByPassengerIdAndUserId(passengerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Saved passenger not found for passengerId: " + passengerId));

        passenger.setName(request.name().trim());
        passenger.setAge(request.age());
        passenger.setGender(request.gender());
        passenger.setBirthPreference(request.birthPreference() != null
                ? request.birthPreference()
                : BirthPreference.NO_PREFERENCE);
        passenger.setIdType(request.idType());
        if (request.idNumber() != null && !request.idNumber().isBlank()) {
            passenger.setIdNumberMasked(securityAuthorizationHelper.maskIdNumber(request.idNumber()));
        }

        return PassengerResponse.from(savedPassengerRepository.save(passenger));
    }

    @Transactional
    public void deletePassenger(String userId, String passengerId) {
        assertProfileExists(userId);

        SavedPassenger passenger = savedPassengerRepository.findByPassengerIdAndUserId(passengerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Saved passenger not found for passengerId: " + passengerId));

        savedPassengerRepository.delete(passenger);
    }

    private void assertProfileExists(String userId) {
        if (!userProfileRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User profile not found for userId: " + userId);
        }
    }

    private UserProfile assertActiveProfile(String userId) {
        UserProfile profile = userProfileRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User profile not found for userId: " + userId));
        if (!profile.isActive()) {
            throw new BusinessRuleException("Cannot modify passengers for a deactivated user account");
        }
        return profile;
    }
}
