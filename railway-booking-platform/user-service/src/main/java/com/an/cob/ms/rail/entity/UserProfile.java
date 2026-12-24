package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.BirthPreference;
import com.an.cob.ms.rail.dto.TravelClass;
import com.an.cob.ms.rail.dto.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "user_profiles",
        indexes = {
                @Index(name = "idx_user_profiles_email", columnList = "email"),
                @Index(name = "idx_user_profiles_mobile", columnList = "mobile"),
                @Index(name = "idx_user_profiles_status", columnList = "status")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserProfile {

    @Id
    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "mobile", nullable = false, length = 20)
    private String mobile;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "nationality", length = 50)
    private String nationality;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_berth_preference", nullable = false, length = 20)
    @Builder.Default
    private BirthPreference defaultBirthPreference = BirthPreference.NO_PREFERENCE;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_travel_class", nullable = false, length = 10)
    @Builder.Default
    private TravelClass defaultTravelClass = TravelClass.AC_3A;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "total_bookings_count", nullable = false)
    @Builder.Default
    private int totalBookingsCount = 0;

    @Column(name = "last_travel_date")
    private LocalDate lastTravelDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        this.updatedAt = now;
        if (this.status == null) {
            this.status = UserStatus.ACTIVE;
        }
        if (this.defaultBirthPreference == null) {
            this.defaultBirthPreference = BirthPreference.NO_PREFERENCE;
        }
        if (this.defaultTravelClass == null) {
            this.defaultTravelClass = TravelClass.AC_3A;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public boolean isActive() {
        return this.status == UserStatus.ACTIVE;
    }

    public void recordConfirmedBooking(LocalDate journeyDate) {
        this.totalBookingsCount += 1;
        if (journeyDate != null && (this.lastTravelDate == null || journeyDate.isAfter(this.lastTravelDate))) {
            this.lastTravelDate = journeyDate;
        }
    }
}
