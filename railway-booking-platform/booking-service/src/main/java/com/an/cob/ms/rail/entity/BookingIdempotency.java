package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.IdempotencyStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "booking_idempotency")
@IdClass(BookingIdempotencyId.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingIdempotency {

    @Id
    @Column(
            name = "user_id",
            length = 36,
            nullable = false,
            updatable = false
    )
    private String userId;

    @Id
    @Column(
            name = "idempotency_key",
            length = 128,
            nullable = false,
            updatable = false
    )
    private String idempotencyKey;

    @Column(
            name = "request_hash",
            length = 64,
            nullable = false
    )
    private String requestHash;

    @Column(name = "booking_id", length = 36)
    private String bookingId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false)
    private IdempotencyStatus status;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}