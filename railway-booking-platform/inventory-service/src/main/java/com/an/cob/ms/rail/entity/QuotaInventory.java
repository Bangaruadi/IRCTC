package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.QuotaType;
import com.an.cob.ms.rail.dto.TravelClass;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "quota_inventory",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_quota_inv_key",
                columnNames = {"train_no", "journey_date", "travel_class", "quota"}
        ),
        indexes = @Index(name = "idx_quota_inv_lookup", columnList = "train_no, journey_date, travel_class")
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuotaInventory {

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

    @Column(name = "total_seats", nullable = false)
    private int totalSeats;

    @Column(name = "available_seats", nullable = false)
    private int availableSeats;

    @Column(name = "held_seats", nullable = false)
    @Builder.Default
    private int heldSeats = 0;

    @Column(name = "booked_seats", nullable = false)
    @Builder.Default
    private int bookedSeats = 0;

    @Column(name = "waitlist_count", nullable = false)
    @Builder.Default
    private int waitlistCount = 0;

    /**
     * Bitwise OR summary mask of segments with active occupancy in this quota bucket.
     */
    @Column(name = "segment_mask", nullable = false)
    @Builder.Default
    private long segmentMask = 0L;

    @Column(name = "updated_at", nullable = false,
            columnDefinition = "DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)")
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @PrePersist
    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }
}