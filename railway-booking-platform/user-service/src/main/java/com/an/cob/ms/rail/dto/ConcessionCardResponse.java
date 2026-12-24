package com.an.cob.ms.rail.dto;

import com.an.cob.ms.rail.entity.ConcessionCard;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ConcessionCardResponse(
    String cardId,
    String userId,
    ConcessionCardType cardType,
    String cardNumberMasked,
    boolean verified,
    LocalDate expiryDate,
    BigDecimal discountPercentage,
    Instant createdAt
) {
    public static ConcessionCardResponse from(ConcessionCard card) {
        return new ConcessionCardResponse(
            card.getCardId(),
            card.getUserId(),
            card.getCardType(),
            card.getCardNumberMasked(),
            card.isVerified(),
            card.getExpiryDate(),
            card.getDiscountPercentage(),
            card.getCreatedAt()
        );
    }
}