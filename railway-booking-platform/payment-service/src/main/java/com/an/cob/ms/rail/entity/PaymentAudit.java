package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable append-only audit log recording every payment state transition with timestamp and actor.
 */
@Entity
@Table(
        name = "payment_audit",
        indexes = {
                @Index(name = "idx_paudit_payment_id", columnList = "payment_id, created_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentAudit {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "payment_id", length = 36, nullable = false, updatable = false)
    private String paymentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 24, updatable = false)
    private PaymentStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", length = 24, nullable = false, updatable = false)
    private PaymentStatus toStatus;

    @Column(name = "actor", length = 100, nullable = false, updatable = false)
    private String actor;

    @Column(name = "reason", length = 255, nullable = false, updatable = false)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID().toString();
        }
        if (this.actor == null) {
            this.actor = "SYSTEM";
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}