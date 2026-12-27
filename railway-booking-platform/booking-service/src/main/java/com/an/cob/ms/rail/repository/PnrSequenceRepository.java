package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.PnrSequence;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PnrSequenceRepository extends JpaRepository<PnrSequence, Long> {
}