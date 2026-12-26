package com.an.cob.ms.rail.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

@Entity
@Table(name = "trains")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Train {

    @Id
    @Column(name = "train_no", nullable = false, length = 10)
    private String trainNo;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "train_type", nullable = false, length = 30)
    private String trainType;

    @Column(name = "source_station_code", nullable = false, length = 10)
    private String sourceStationCode;

    @Column(name = "destination_station_code", nullable = false, length = 10)
    private String destinationStationCode;

    /**
     * 7-bit running days mask (bit 0 = Monday ... bit 6 = Sunday; 127 = daily).
     */
    @Column(name = "running_days_mask", nullable = false)
    @Builder.Default
    private int runningDaysMask = 127;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;
}