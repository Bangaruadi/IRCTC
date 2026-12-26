package com.an.cob.ms.rail.repository;


import com.an.cob.ms.rail.entity.Train;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrainRepository extends JpaRepository<Train, String> {

    List<Train> findByTrainNoInAndActiveTrue(List<String> trainNos);
}