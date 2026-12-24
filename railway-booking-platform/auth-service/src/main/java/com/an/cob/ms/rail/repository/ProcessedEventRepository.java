package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.ProcessedEvent;
import com.an.cob.ms.rail.entity.ProcessedEventId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEventId> {
}
