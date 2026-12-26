package com.an.cob.ms.rail.repository;


import com.an.cob.ms.rail.entity.TrainRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface TrainRunRepository extends JpaRepository<TrainRun, Long> {

    Optional<TrainRun> findByTrainNoAndJourneyDate(String trainNo, LocalDate journeyDate);
}