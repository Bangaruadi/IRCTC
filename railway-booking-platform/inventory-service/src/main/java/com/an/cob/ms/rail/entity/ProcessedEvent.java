package com.an.cob.ms.rail.entity;

import jakarta.persistence.*;

import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "processed_events")
@Getter
@NoArgsConstructor
public class ProcessedEvent {

    @EmbeddedId
    private ProcessedEventId id;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "processed_at", nullable = false, updatable = false
            ,columnDefinition = "DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)")
    private Instant processedAt;

    public ProcessedEvent(String consumerName, String eventId, String eventType) {
        this.id = new ProcessedEventId(consumerName, eventId);
        this.eventType = eventType;
        this.processedAt = Instant.now();
    }

    @PrePersist
    void touch() {
        if(this.processedAt == null) {
            this.processedAt = Instant.now();
        }
    }
}