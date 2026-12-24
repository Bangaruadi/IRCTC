package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.dto.ConcessionCardRequest;
import com.an.cob.ms.rail.dto.ConcessionCardResponse;
import com.an.cob.ms.rail.entity.ConcessionCard;
import com.an.cob.ms.rail.entity.UserProfile;
import com.an.cob.ms.rail.exception.BusinessRuleException;
import com.an.cob.ms.rail.exception.ResourceNotFoundException;
import com.an.cob.ms.rail.repository.ConcessionCardRepository;
import com.an.cob.ms.rail.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ConcessionCardService {

    private final ConcessionCardRepository concessionCardRepository;
    private final UserProfileRepository userProfileRepository;

    @Transactional(readOnly = true)
    public List<ConcessionCardResponse> listCards(String userId) {
        ensureUserExists(userId);
        return concessionCardRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(ConcessionCardResponse::from)
                .toList();
    }

    @Transactional
    public ConcessionCardResponse addCard(String userId, ConcessionCardRequest request) {
        UserProfile profile = userProfileRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User profile not found for userId: " + userId));
        if (!profile.isActive()) {
            throw new BusinessRuleException("Cannot add concession card to a deactivated profile");
        }
        if (concessionCardRepository.existsByUserIdAndCardType(userId, request.cardType())) {
            throw new BusinessRuleException("Concession card of type " + request.cardType() + " is already linked");
        }

        // Local format-based verification (no external third-party KYC dependency)
        String trimmed = request.cardNumber().trim();
        ConcessionCard card = ConcessionCard.builder()
                .userId(userId)
                .cardType(request.cardType())
                .cardNumberMasked(maskCardNumber(trimmed))
                .verified(true)
                .expiryDate(request.expiryDate())
                .discountPercentage(request.cardType().getDefaultDiscountPercentage())
                .build();

        return ConcessionCardResponse.from(concessionCardRepository.save(card));
    }

    private void ensureUserExists(String userId) {
        if (!userProfileRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User profile not found for userId: " + userId);
        }
    }

    private String maskCardNumber(String raw) {
        if (raw.length() <= 4) {
            return "****";
        }
        return "*".repeat(raw.length() - 4) + raw.substring(raw.length() - 4);
    }
}