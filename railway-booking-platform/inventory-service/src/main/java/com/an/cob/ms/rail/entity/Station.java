package com.an.cob.ms.rail.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "stations", indexes = {
        @Index(name = "idx_station_name", columnList = "name"),
        @Index(name = "idx_station_city", columnList = "city")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Station {

    @Id
    @Column(name = "station_code", nullable = false, length = 10)
    private String stationCode;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "city", nullable = false, length = 80)
    private String city;

    @Column(name = "state", nullable = false, length = 80)
    private String state;

    @Column(name = "zone", nullable = false, length = 20)
    private String zone;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;
}