package com.an.cob.ms.rail.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalTime;

@Entity
@Table(
        name = "route_stops",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_route_train_order", columnNames = {"train_no", "stop_order"}),
                @UniqueConstraint(name = "uk_route_train_station", columnNames = {"train_no", "station_code"})
        },
        indexes = {
                @Index(name = "idx_route_station", columnList = "station_code"),
                @Index(name = "idx_route_train", columnList = "train_no, stop_order")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RouteStop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "train_no", nullable = false, length = 10)
    private String trainNo;

    @Column(name = "station_code", nullable = false, length = 10)
    private String stationCode;

    /**
     * 0-based stop sequence used to compute intermediate station segment bitmasks.
     */
    @Column(name = "stop_order", nullable = false)
    private int stopOrder;

    @Column(name = "arrival_time")
    private LocalTime arrivalTime;

    @Column(name = "departure_time")
    private LocalTime departureTime;

    @Column(name = "halt_minutes", nullable = false)
    private int haltMinutes;

    @Column(name = "distance_km", nullable = false)
    private int distanceKm;

    @Column(name = "day_offset", nullable = false)
    @Builder.Default
    private int dayOffset = 0;

    @Column(name = "platform", length = 10)
    private String platform;
}
