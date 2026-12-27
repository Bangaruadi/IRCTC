package com.an.cob.ms.rail.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.booking")
@Getter
@Setter
public class BookingProperties {

    /**
     * Seat hold window in seconds (5 minutes = 300s, matching inventory-service).
     */
    private long seatHoldTtlSeconds = 300L;

    /**
     * Redis idempotency key TTL in seconds (24 hours = 86400s).
     */
    private long idempotencyTtlSeconds = 86400L;

    /**
     * Maximum passengers allowed per General/other booking (IRCTC rule = 6).
     */
    private int maxPassengersPerBooking = 6;

    /**
     * Maximum passengers allowed per Tatkal/Premium Tatkal booking (IRCTC rule = 4).
     */
    private int maxTatkalPassengersPerBooking = 4;

    /**
     * Polling interval in milliseconds for the transactional outbox publisher.
     */
    private long outboxPollMs = 2000L;

    /**
     * Maximum unpublished outbox events processed per poll cycle.
     */
    private int outboxBatchSize = 50;

    /**
     * Polling interval in milliseconds for sweeping expired PENDING bookings.
     */
    private long expirySweepMs = 5000L;

    /**
     * Base S3 URL for e-ticket PDF pre-signed downloads.
     */
    private String ticketsS3BaseUrl = "";

    /**
     * Pre-signed S3 URL validity in seconds.
     */
    private long ticketPresignedTtlSeconds = 900L;
}
