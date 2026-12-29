package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.PaymentProvider;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(
        name = "payment_reconciliation",
        indexes = {
                @Index(name = "idx_recon_run_date", columnList = "run_date"),
                @Index(name = "idx_recon_payment_id", columnList = "payment_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReconciliationRecord {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "run_date", nullable = false)
    private LocalDate runDate;

    @Column(name = "payment_id", length = 36, nullable = false)
    private String paymentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", length = 20, nullable = false)
    private PaymentProvider provider;

    @Column(name = "internal_status", length = 24, nullable = false)
    private String internalStatus;

    @Column(name = "gateway_status", length = 24, nullable = false)
    private String gatewayStatus;

    @Column(name = "internal_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal internalAmount;

    @Column(name = "gateway_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal gatewayAmount;

    @Column(name = "mismatch_flag", nullable = false)
    private boolean mismatchFlag;

    @Column(name = "resolution_note", length = 255)
    private String resolutionNote;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID().toString();
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}