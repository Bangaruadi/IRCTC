package com.an.cob.ms.rail.repository;


import com.an.cob.ms.rail.dto.TravelClass;
import com.an.cob.ms.rail.entity.TrainFare;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TrainFareRepository extends JpaRepository<TrainFare, Long> {

    Optional<TrainFare> findByTrainNoAndTravelClass(String trainNo, TravelClass travelClass);

    List<TrainFare> findByTrainNo(String trainNo);
}