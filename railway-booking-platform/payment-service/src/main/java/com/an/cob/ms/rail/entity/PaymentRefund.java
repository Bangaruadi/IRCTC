package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.PaymentMethod;
import com.an.cob.ms.rail.dto.PaymentProvider;
import com.an.cob.ms.rail.dto.RefundStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "payment_refunds",
        indexes = {
                @Index(name = "idx_refunds_payment_id", columnList = "payment_id"),
                @Index(name = "idx_refunds_booking_id", columnList = "booking_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentRefund {

    @Id
    @Column(name = "refund_id", length = 36, nullable = false, updatable = false)
    private String refundId;

    @Column(name = "payment_id", length = 36, nullable = false)
    private String paymentId;

    @Column(name = "booking_id", length = 36, nullable = false)
    private String bookingId;

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 20, nullable = false)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", length = 20, nullable = false)
    private PaymentProvider provider;

    @Column(name = "provider_refund_id", length = 100, unique = true)
    private String providerRefundId;

    @Column(name = "reason", length = 255)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false)
    private RefundStatus status;

    @Column(name = "estimated_settlement", length = 32, nullable = false)
    private String estimatedSettlement;

    @Column(name = "initiated_at", nullable = false, updatable = false)
    private Instant initiatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @PrePersist
    void onCreate() {
        if (this.refundId == null) {
            this.refundId = UUID.randomUUID().toString();
        }
        if (this.currency == null) {
            this.currency = "INR";
        }
        if (this.initiatedAt == null) {
            this.initiatedAt = Instant.now();
        }
    }
}