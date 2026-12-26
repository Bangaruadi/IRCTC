package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.config.InventoryProperties;
import com.an.cob.ms.rail.dto.QuotaType;
import com.an.cob.ms.rail.dto.TravelClass;
import com.an.cob.ms.rail.entity.Station;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.Limit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class RedisLockAndCacheService {

    public static final String STATION_AUTOCOMPLETE_KEY = "stations:autocomplete";

    private static final DefaultRedisScript<Long> COMPARE_AND_DELETE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class
    );

    private final StringRedisTemplate redisTemplate;
    private final InventoryProperties properties;

    public enum LockAcquireStatus {
        ACQUIRED,
        ALREADY_LOCKED,
        REDIS_UNAVAILABLE
    }

    public record CacheLookup(String value, boolean hit, boolean redisAvailable) {
        public static CacheLookup hit(String value) {
            return new CacheLookup(value, true, true);
        }

        public static CacheLookup miss() {
            return new CacheLookup(null, false, true);
        }

        public static CacheLookup unavailable() {
            return new CacheLookup(null, false, false);
        }
    }

    // --- Key Builders ---

    public String seatHoldKey(String trainNo, LocalDate date, String coach, int seatNo) {
        return String.format("seat_hold:%s:%s:%s:%d", trainNo, date, coach, seatNo);
    }

    public String searchCacheKey(String from, String to, LocalDate date, TravelClass travelClass, QuotaType quota) {
        String cls = travelClass != null ? travelClass.name() : "ALL";
        String qt = quota != null ? quota.name() : QuotaType.GN.name();
        return String.format("search:%s:%s:%s:%s:%s",
                from.toUpperCase(), to.toUpperCase(), date, cls, qt);
    }

    // --- Tier 1 Memory Lock (SETNX + TTL) ---

    public LockAcquireStatus acquireSeatHold(String trainNo, LocalDate date, String coach, int seatNo, String lockId) {
        String key = seatHoldKey(trainNo, date, coach, seatNo);
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(
                    key, lockId, Duration.ofSeconds(properties.getSeatLockTtlSeconds()));
            if (Boolean.TRUE.equals(acquired)) {
                log.debug("[inventory-service] Acquired Tier-1 Redis lock key={} lockId={}", key, lockId);
                return LockAcquireStatus.ACQUIRED;
            }
            return LockAcquireStatus.ALREADY_LOCKED;
        } catch (Exception ex) {
            log.warn("[inventory-service] Redis unavailable during seat lock acquire for key={} (falling back to DB @Version): {}",
                    key, ex.getMessage());
            return LockAcquireStatus.REDIS_UNAVAILABLE;
        }
    }

    /**
     * Releases a seat lock only if the stored owner token matches {@code expectedLockId}.
     */
    public void releaseSeatHold(String trainNo, LocalDate date, String coach, int seatNo, String expectedLockId) {
        String key = seatHoldKey(trainNo, date, coach, seatNo);
        try {
            if (expectedLockId == null || expectedLockId.isBlank()) {
                redisTemplate.delete(key);
                return;
            }
            Long deleted = redisTemplate.execute(
                    COMPARE_AND_DELETE_SCRIPT,
                    Collections.singletonList(key),
                    expectedLockId
            );
            log.debug("[inventory-service] Released Tier-1 Redis lock key={} lockId={} deleted={}",
                    key, expectedLockId, deleted);
        } catch (Exception ex) {
            log.warn("[inventory-service] Redis unavailable while releasing lock key={}: {}", key, ex.getMessage());
        }
    }

    public Optional<Boolean> isSeatHeldInRedis(String trainNo, LocalDate date, String coach, int seatNo) {
        String key = seatHoldKey(trainNo, date, coach, seatNo);
        try {
            return Optional.of(Boolean.TRUE.equals(redisTemplate.hasKey(key)));
        } catch (Exception ex) {
            log.warn("[inventory-service] Redis unavailable while checking seat hold key={}: {}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    public boolean isRedisHealthy() {
        try {
            String pong = redisTemplate.getConnectionFactory() != null
                    ? redisTemplate.getConnectionFactory().getConnection().ping()
                    : null;
            return pong != null;
        } catch (Exception ex) {
            return false;
        }
    }

    // --- L1 Search Availability Cache (5-minute TTL, Fail-Open) ---

    public CacheLookup getCachedSearch(String cacheKey) {
        try {
            String val = redisTemplate.opsForValue().get(cacheKey);
            return val != null ? CacheLookup.hit(val) : CacheLookup.miss();
        } catch (Exception ex) {
            log.warn("[inventory-service] Redis L1 cache lookup failed (fail-open) for key={}: {}",
                    cacheKey, ex.getMessage());
            return CacheLookup.unavailable();
        }
    }

    public void putCachedSearch(String cacheKey, String jsonPayload) {
        try {
            redisTemplate.opsForValue().set(
                    cacheKey, jsonPayload, Duration.ofSeconds(properties.getSearchCacheTtlSeconds()));
        } catch (Exception ex) {
            log.warn("[inventory-service] Redis L1 cache write failed for key={}: {}", cacheKey, ex.getMessage());
        }
    }

    public void evictSearchCachesForDate(LocalDate date) {
        try {
            Set<String> keys = redisTemplate.keys("search:*:*:" + date + ":*");
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
                log.debug("[inventory-service] Evicted {} L1 search cache entries for date={}", keys.size(), date);
            }
        } catch (Exception ex) {
            log.warn("[inventory-service] Redis L1 cache eviction failed for date={}: {}", date, ex.getMessage());
        }
    }

    // --- Station Autocomplete (Redis Sorted Set ZSET + ZRANGEBYLEX) ---

    public void loadStationAutocomplete(List<Station> stations) {
        if (stations == null || stations.isEmpty()) {
            return;
        }
        try {
            redisTemplate.delete(STATION_AUTOCOMPLETE_KEY);
            for (Station s : stations) {
                String code = s.getStationCode().toUpperCase();
                redisTemplate.opsForZSet().add(STATION_AUTOCOMPLETE_KEY, code.toLowerCase() + "|" + code, 0.0);
                redisTemplate.opsForZSet().add(STATION_AUTOCOMPLETE_KEY, s.getName().toLowerCase() + "|" + code, 0.0);
                redisTemplate.opsForZSet().add(STATION_AUTOCOMPLETE_KEY, s.getCity().toLowerCase() + "|" + code, 0.0);
            }
            log.info("[inventory-service] Loaded {} stations into Redis ZSET '{}'",
                    stations.size(), STATION_AUTOCOMPLETE_KEY);
        } catch (Exception ex) {
            log.warn("[inventory-service] Failed to load station autocomplete into Redis ZSET (will fallback to DB): {}",
                    ex.getMessage());
        }
    }

    /**
     * Sub-10ms lexicographical prefix lookup using ZRANGEBYLEX.
     * Returns empty Optional if Redis is unavailable so caller can fail-open to DB.
     */
    public Optional<List<String>> autocompleteStationCodes(String query, int maxResults) {
        if (query == null || query.isBlank()) {
            return Optional.of(List.of());
        }
        String prefix = query.trim().toLowerCase();
        try {
            Range<String> lexRange = Range.from(Range.Bound.inclusive(prefix))
                    .to(Range.Bound.inclusive(prefix + "\uffff"));
            Set<String> matches = redisTemplate.opsForZSet()
                    .rangeByLex(STATION_AUTOCOMPLETE_KEY, lexRange, Limit.limit().count(maxResults * 3));
            if (matches == null || matches.isEmpty()) {
                return Optional.of(List.of());
            }
            Set<String> orderedCodes = new LinkedHashSet<>();
            for (String member : matches) {
                int sep = member.lastIndexOf('|');
                if (sep > 0 && sep + 1 < member.length()) {
                    orderedCodes.add(member.substring(sep + 1));
                    if (orderedCodes.size() >= maxResults) {
                        break;
                    }
                }
            }
            return Optional.of(List.copyOf(orderedCodes));
        } catch (Exception ex) {
            log.warn("[inventory-service] Redis ZRANGEBYLEX autocomplete failed (falling back to DB): {}",
                    ex.getMessage());
            return Optional.empty();
        }
    }
}
