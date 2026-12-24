package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.ConcessionCardType;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(
        name = "concession_cards",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_concession_user_type",
                columnNames = {"user_id", "card_type"}
        ),
        indexes = @Index(name = "idx_concession_cards_user", columnList = "user_id")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConcessionCard {

    @Id
    @Column(name = "card_id", nullable = false, length = 36)
    private String cardId;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "card_type", nullable = false, length = 30)
    private ConcessionCardType cardType;

    @Column(name = "card_number_masked", nullable = false, length = 40)
    private String cardNumberMasked;

    @Column(name = "verified", nullable = false)
    private boolean verified;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "discount_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal discountPercentage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.cardId == null) {
            this.cardId = UUID.randomUUID().toString();
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
