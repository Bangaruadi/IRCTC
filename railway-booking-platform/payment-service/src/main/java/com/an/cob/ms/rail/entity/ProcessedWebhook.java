package com.an.cob.ms.rail.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "processed_webhooks")
@IdClass(ProcessedWebhookId.class)
@Getter
@Setter
@NoArgsConstructor
public class ProcessedWebhook {

    @Id
    @Column(name = "provider", length = 30, nullable = false)
    private String provider;

    @Id
    @Column(name = "provider_event_id", length = 120, nullable = false)
    private String providerEventId;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    public ProcessedWebhook(String provider, String providerEventId) {
        this.provider = provider;
        this.providerEventId = providerEventId;
        this.processedAt = Instant.now();
    }

    @PrePersist
    void onCreate() {
        if (this.processedAt == null) {
            this.processedAt = Instant.now();
        }
    }
}