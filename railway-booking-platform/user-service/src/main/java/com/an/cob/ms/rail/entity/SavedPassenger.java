package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.BirthPreference;
import com.an.cob.ms.rail.dto.Gender;
import com.an.cob.ms.rail.dto.IdType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "saved_passengers",
        indexes = {
                @Index(name = "idx_saved_passengers_user_id", columnList = "user_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SavedPassenger {

    @Id
    @Column(name = "passenger_id", nullable = false, length = 36)
    private String passengerId;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "age", nullable = false)
    private int age;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false, length = 15)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    @Column(name = "berth_preference", nullable = false, length = 20)
    @Builder.Default
    private BirthPreference birthPreference = BirthPreference.NO_PREFERENCE;

    @Enumerated(EnumType.STRING)
    @Column(name = "id_type", length = 25)
    private IdType idType;

    @Column(name = "id_number_masked", length = 40)
    private String idNumberMasked;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.passengerId == null) {
            this.passengerId = UUID.randomUUID().toString();
        }
        this.createdAt = now;
        this.updatedAt = now;
        if (this.birthPreference == null) {
            this.birthPreference = BirthPreference.NO_PREFERENCE;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
