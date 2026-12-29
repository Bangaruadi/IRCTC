package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.BerthType;
import com.an.cob.ms.rail.dto.QuotaType;
import com.an.cob.ms.rail.dto.SeatStatus;
import com.an.cob.ms.rail.dto.TravelClass;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Physical seat allocation row with Tier 2 Optimistic Locking (@Version) and
 * intermediate-station segment bitmask occupancy tracking.
 */
@Entity
@Table(
        name = "seat_allocations",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_seat_alloc_physical",
                columnNames = {"train_no", "journey_date", "coach", "seat_no"}
        ),
        indexes = {
                @Index(name = "idx_seat_alloc_lookup", columnList = "train_no, journey_date, travel_class, quota"),
                @Index(name = "idx_seat_alloc_booking", columnList = "active_booking_id"),
                @Index(name = "idx_seat_alloc_expiry", columnList = "status, lock_expires_at")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeatAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "train_no", nullable = false, length = 10)
    private String trainNo;

    @Column(name = "journey_date", nullable = false)
    private LocalDate journeyDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "travel_class", nullable = false, length = 12)
    private TravelClass travelClass;

    @Enumerated(EnumType.STRING)
    @Column(name = "quota", nullable = false, length = 10)
    private QuotaType quota;

    @Column(name = "coach", nullable = false, length = 10)
    private String coach;

    @Column(name = "seat_no", nullable = false)
    private int seatNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "berth_type", nullable = false, length = 10)
    private BerthType berthType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    @Builder.Default
    private SeatStatus status = SeatStatus.AVAILABLE;

    /**
     * Bitmask of confirmed BOOKED route segments for this physical seat.
     */
    @Column(name = "segment_mask", nullable = false)
    @Builder.Default
    private long segmentMask = 0L;

    /**
     * Bitmask of segments currently HELD by {@link #lockId} awaiting payment/confirmation.
     */
    @Column(name = "pending_segment_mask", nullable = false)
    @Builder.Default
    private long pendingSegmentMask = 0L;

    @Column(name = "lock_id", length = 64)
    private String lockId;

    @Column(name = "active_booking_id", length = 64)
    private String activeBookingId;

    @Column(name = "locked_by_user_id", length = 64)
    private String lockedByUserId;

    @Column(name = "lock_expires_at")
    private Instant lockExpiresAt;

    @Column(name = "updated_at", nullable = false
            ,columnDefinition = "DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)")
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @PrePersist
    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }

    public boolean isHoldExpired(Instant now) {
        return this.status == SeatStatus.HELD
                && this.lockExpiresAt != null
                && !this.lockExpiresAt.isAfter(now);
    }
}
