package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.TrainRunStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "train_runs",
        uniqueConstraints = @UniqueConstraint(name = "uk_train_run_date", columnNames = {"train_no", "journey_date"}),
        indexes = @Index(name = "idx_train_run_date", columnList = "journey_date")
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrainRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "train_no", nullable = false, length = 10)
    private String trainNo;

    @Column(name = "journey_date", nullable = false)
    private LocalDate journeyDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private TrainRunStatus status = TrainRunStatus.SCHEDULED;

    @Column(name = "total_stops", nullable = false)
    private int totalStops;

    @Column(name = "created_at", nullable = false, updatable = false
            ,columnDefinition = "DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)")
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false
            ,columnDefinition = "DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)")
    private Instant updatedAt;

    @Version
    @Column(name="version",nullable = false)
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