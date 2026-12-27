package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.OutboxEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, String> {
    List<OutboxEvent> findByPublishedAtIsNullOrderByCreatedAtAsc(Pageable pageable);
    List<OutboxEvent> findByAggregateIdOrderByCreatedAtAsc(String aggregateId);
}