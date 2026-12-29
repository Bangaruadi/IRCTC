package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.PaymentMethod;
import com.an.cob.ms.rail.dto.PaymentProvider;
import com.an.cob.ms.rail.dto.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "payments",
        indexes = {
                @Index(name = "idx_payments_booking_id", columnList = "booking_id"),
                @Index(name = "idx_payments_user_created", columnList = "user_id, created_at"),
                @Index(name = "idx_payments_status_updated", columnList = "status, updated_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    @Id
    @Column(name = "payment_id", length = 36, nullable = false, updatable = false)
    private String paymentId;

    @Column(name = "booking_id", length = 36, nullable = false)
    private String bookingId;

    @Column(name = "lock_id", length = 36)
    private String lockId;

    @Column(name = "user_id", length = 36, nullable = false)
    private String userId;

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "convenience_fee", precision = 10, scale = 2, nullable = false)
    private BigDecimal convenienceFee;

    @Column(name = "total_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal totalAmount;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 20, nullable = false)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", length = 20, nullable = false)
    private PaymentProvider provider;

    @Column(name = "provider_order_id", length = 100, nullable = false, unique = true)
    private String providerOrderId;

    @Column(name = "provider_payment_id", length = 100)
    private String providerPaymentId;

    @Column(name = "gateway_url", length = 500)
    private String gatewayUrl;

    @Column(name = "upi_deep_link", length = 500)
    private String upiDeepLink;

    @Column(name = "customer_email", length = 150)
    private String customerEmail;

    @Column(name = "customer_phone", length = 30)
    private String customerPhone;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false)
    private PaymentStatus status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (this.paymentId == null) {
            this.paymentId = UUID.randomUUID().toString();
        }
        if (this.currency == null) {
            this.currency = "INR";
        }
        if (this.convenienceFee == null) {
            this.convenienceFee = BigDecimal.ZERO;
        }
        if (this.totalAmount == null && this.amount != null) {
            this.totalAmount = this.amount.add(this.convenienceFee);
        }
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}