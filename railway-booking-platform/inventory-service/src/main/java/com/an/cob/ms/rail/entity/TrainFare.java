package com.an.cob.ms.rail.entity;

import com.an.cob.ms.rail.dto.TravelClass;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(
        name = "train_fares",
        uniqueConstraints = @UniqueConstraint(name = "uk_fare_train_class", columnNames = {"train_no", "travel_class"})
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrainFare {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "train_no", nullable = false, length = 10)
    private String trainNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "travel_class", nullable = false, length = 12)
    private TravelClass travelClass;

    @Column(name = "base_fare_per_km", nullable = false, precision = 10, scale = 2)
    private BigDecimal baseFarePerKm;

    @Column(name = "min_base_fare", nullable = false, precision = 10, scale = 2)
    private BigDecimal minBaseFare;

    @Column(name = "reservation_charge", nullable = false, precision = 10, scale = 2)
    private BigDecimal reservationCharge;

    @Column(name = "superfast_charge", nullable = false, precision = 10, scale = 2)
    private BigDecimal superfastCharge;

    @Column(name = "gst_percent", nullable = false, precision = 5, scale = 2)
    private BigDecimal gstPercent;
}