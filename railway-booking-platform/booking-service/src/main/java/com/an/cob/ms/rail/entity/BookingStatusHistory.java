package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.BookingStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "booking_status_history",
        indexes = {
                @Index(name = "idx_booking_status_history_booking", columnList = "booking_id, changed_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingStatusHistory {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "booking_id", length = 36, nullable = false, updatable = false)
    private String bookingId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 24)
    private BookingStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", length = 24, nullable = false)
    private BookingStatus toStatus;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID().toString();
        }
        if (this.changedAt == null) {
            this.changedAt = Instant.now();
        }
    }
}