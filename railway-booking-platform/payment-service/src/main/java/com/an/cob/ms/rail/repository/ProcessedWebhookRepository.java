package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.ProcessedWebhook;
import com.an.cob.ms.rail.entity.ProcessedWebhookId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedWebhookRepository extends JpaRepository<ProcessedWebhook, ProcessedWebhookId> {
}