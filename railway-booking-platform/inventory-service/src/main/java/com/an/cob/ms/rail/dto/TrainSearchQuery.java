package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TrainSearchQuery {

    @NotBlank(message = "from station code is required")
    private String from;

    @NotBlank(message = "to station code is required")
    private String to;

    @NotNull(message = "journey date is required")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;

    private TravelClass travelClass;

    private QuotaType quota = QuotaType.GN;

    private int page = 0;

    private int size = 20;
}