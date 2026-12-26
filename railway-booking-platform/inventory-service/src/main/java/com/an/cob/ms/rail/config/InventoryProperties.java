package com.an.cob.ms.rail.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@ConfigurationProperties(prefix = "app.inventory")
@Getter
@Setter
public class InventoryProperties {

    /**
     * Tier 1 Redis & Tier 2 DB seat hold TTL in seconds (default: 5 minutes = 300s).
     */
    private long seatLockTtlSeconds = 300L;

    /**
     * L1 Redis search availability cache TTL in seconds (default: 5 minutes = 300s).
     */
    private long searchCacheTtlSeconds = 300L;

    /**
     * Periodic sweeper interval in milliseconds to release expired HELD rows in DB.
     */
    private long lockExpirySweepMs = 30_000L;

    /**
     * Whether to seed sample Indian Railways stations, trains, schedules, and seat layouts on startup when
     */
    private boolean seedSampleData = true;

}

