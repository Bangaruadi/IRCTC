package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.QuotaType;
import com.an.cob.ms.rail.dto.TravelClass;
import com.an.cob.ms.rail.dto.WaitlistStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "waitlist_entries",
        indexes = {
                @Index(name = "idx_waitlist_pnr", columnList = "pnr", unique = true),
                @Index(name = "idx_waitlist_queue", columnList = "train_no, journey_date, travel_class, quota, status, waitlist_position")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Waitlist {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pnr", nullable = false, length = 20, unique = true)
    private String pnr;

    @Column(name = "booking_id", nullable = false, length = 64)
    private String bookingId;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "passenger_id", length = 64)
    private String passengerId;

    @Column(name = "train_no", nullable = false, length = 10)
    private String trainNo;

    @Column(name = "journey_date", nullable = false)
    private LocalDate journeyDate;

    @Column(name = "from_station", nullable = false, length = 10)
    private String fromStation;

    @Column(name = "to_station", nullable = false, length = 10)
    private String toStation;

    @Enumerated(EnumType.STRING)
    @Column(name = "travel_class", nullable = false, length = 12)
    private TravelClass travelClass;

    @Enumerated(EnumType.STRING)
    @Column(name = "quota", nullable = false, length = 10)
    private QuotaType quota;

    @Column(name = "waitlist_position", nullable = false)
    private int waitlistPosition;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    @Builder.Default
    private WaitlistStatus status = WaitlistStatus.WAITING;

    @Column(name = "created_at", nullable = false, updatable = false
            ,columnDefinition = "DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)")
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false
            ,columnDefinition = "DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)")
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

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
