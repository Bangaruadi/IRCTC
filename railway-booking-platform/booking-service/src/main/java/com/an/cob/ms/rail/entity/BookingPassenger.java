package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.BirthPreference;
import com.an.cob.ms.rail.dto.Gender;
import com.an.cob.ms.rail.dto.PassengerBookingStatus;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(
        name = "booking_passengers",
        indexes = {
                @Index(name = "idx_booking_passengers_booking_id", columnList = "booking_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingPassenger {

    @Id
    @Column(name = "id", length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Column(name = "saved_passenger_id", length = 36)
    private String savedPassengerId;

    @Column(name = "name", length = 120, nullable = false)
    private String name;

    @Column(name = "age", nullable = false)
    private int age;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", length = 16, nullable = false)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    @Column(name = "berth_preference", length = 24)
    private BirthPreference berthPreference;

    @Column(name = "seat_no", length = 24)
    private String seatNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "passenger_status", length = 16, nullable = false)
    @Builder.Default
    private PassengerBookingStatus passengerStatus = PassengerBookingStatus.CNF;

    @PrePersist
    void onCreate() {
        if (this.id == null) {
            this.id = UUID.randomUUID().toString();
        }
    }
}