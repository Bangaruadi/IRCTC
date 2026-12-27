package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.BookingStatus;
import com.an.cob.ms.rail.dto.QuotaType;
import com.an.cob.ms.rail.dto.TravelClass;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "bookings",
        indexes = {
                @Index(name = "idx_bookings_user_created", columnList = "user_id, created_at"),
                @Index(name = "idx_bookings_status_expires", columnList = "status, expires_at"),
                @Index(name = "idx_bookings_lock_id", columnList = "lock_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Booking {

    @Id
    @Column(name = "booking_id", length = 36, nullable = false, updatable = false)
    private String bookingId;

    @Column(name = "user_id", length = 36, nullable = false, updatable = false)
    private String userId;

    @Column(name = "train_no", length = 16, nullable = false)
    private String trainNo;

    @Column(name = "journey_date", nullable = false)
    private LocalDate journeyDate;

    @Column(name = "from_station", length = 10, nullable = false)
    private String fromStation;

    @Column(name = "to_station", length = 10, nullable = false)
    private String toStation;

    @Enumerated(EnumType.STRING)
    @Column(name = "class_code", length = 16, nullable = false)
    private TravelClass classCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "quota", length = 16, nullable = false)
    private QuotaType quota;

    @Column(name = "lock_id", length = 36)
    private String lockId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 24, nullable = false)
    private BookingStatus status;

    @Column(name = "amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal amount;

    @Column(name = "pnr", length = 16, unique = true)
    private String pnr;

    @Column(name = "payment_id", length = 64)
    private String paymentId;

    @Column(name = "payment_gateway_url", length = 512)
    private String paymentGatewayUrl;

    @Column(name = "payment_status", length = 32)
    private String paymentStatus;

    @Column(name = "ticket_s3_key", length = 255)
    private String ticketS3Key;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Builder.Default
    @OneToMany(mappedBy = "booking", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<BookingPassenger> passengers = new ArrayList<>();

    public void addPassenger(BookingPassenger passenger) {
        passenger.setBooking(this);
        this.passengers.add(passenger);
    }

    @PrePersist
    void onCreate() {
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