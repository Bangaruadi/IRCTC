package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.client.DownstreamVerificationClientService;
import com.an.cob.ms.rail.config.InventoryProperties;
import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.QuotaInventory;
import com.an.cob.ms.rail.entity.RouteStop;
import com.an.cob.ms.rail.entity.SeatAllocation;
import com.an.cob.ms.rail.entity.Waitlist;
import com.an.cob.ms.rail.exception.BusinessRuleException;
import com.an.cob.ms.rail.exception.ResourceNotFoundException;
import com.an.cob.ms.rail.exception.SeatAlreadyLockedException;
import com.an.cob.ms.rail.kafka.InventoryEventProducer;
import com.an.cob.ms.rail.repository.QuotaInventoryRepository;
import com.an.cob.ms.rail.repository.RouteStopRepository;
import com.an.cob.ms.rail.repository.SeatAllocationRepository;
import com.an.cob.ms.rail.repository.WaitlistRepository;
import com.an.cob.ms.rail.util.SegmentBitmaskUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Core Inventory & Two-Tier BookMyShow-style Seat Locking Service:
 * <ul>
 *   <li><b>Tier 1 (Redis SETNX + 5-min TTL):</b> Atomic memory lock on {@code seat_hold:{trainNo}:{date}:{coach}:{seatNo}}
 *       blocks concurrent users immediately before hitting the database.</li>
 *   <li><b>Tier 2 (Database @Version Optimistic Locking):</b> Row-level versioned update on {@code seat_allocations}
 *       guarantees zero double-booking without locking the table.</li>
 *   <li><b>Intermediate Station Segment Bitmask:</b> Uses bitwise AND/OR across route stops so non-overlapping
 *       journeys can safely share the same physical seat.</li>
 *   <li><b>Automatic Expiry & Payment-Failure Rollback:</b> Scheduled sweeper + Kafka PaymentFailed consumer
 *       immediately release timed-out or failed holds back to AVAILABLE.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryLockService {

    private final SeatAllocationRepository seatAllocationRepository;
    private final QuotaInventoryRepository quotaInventoryRepository;
    private final RouteStopRepository routeStopRepository;
    private final WaitlistRepository waitlistRepository;
    private final RedisLockAndCacheService redisService;
    private final DownstreamVerificationClientService verificationClient;
    private final InventoryEventProducer eventProducer;
    private final InventoryProperties properties;
    private final TransactionTemplate transactionTemplate;

    /**
     * Local timer state tracking active booking hold expirations triggered by BookingInitiated events.
     */
    private final Map<String, Instant> activeBookingHoldTimers = new ConcurrentHashMap<>();

    // =========================================================================
    // POST /api/v1/inventory/lock - Two-Tier Seat Lock (5-minute TTL)
    // =========================================================================

    public SeatLockResponse lockSeats(SeatLockRequest request) {
        String from = request.fromStation().trim().toUpperCase();
        String to = request.toStation().trim().toUpperCase();

        // 1. Resolve route stops & compute intermediate-station segment bitmask
        long segmentMask = resolveSegmentMask(request.trainNo(), from, to);

        if(request.passengerIds().size() != request.seats().size()){
            throw new BusinessRuleException("Number of passengers "+request.passengerIds().size()+" must match number of selected seats"+request.seats().size());
        }

        // 2. IDOR Protection: Verify submitted passengerIds belong to userId in user-service
        if (!request.passengerIds().isEmpty()) {
            verificationClient.verifyPassengersBelongToUser(request.userId(), request.passengerIds());
        }

        // 3. Deterministic seat ordering prevents multi-seat deadlock/livelock
        List<SeatLockRequest.SeatSelection> orderedSeats = request.seats().stream()
                .distinct()
                .sorted(Comparator.comparing(SeatLockRequest.SeatSelection::coach)
                        .thenComparingInt(SeatLockRequest.SeatSelection::seatNo))
                .toList();

        String lockId = "LOCK-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        long ttlSeconds = properties.getSeatLockTtlSeconds();

        // 4. Tier 1: Acquire atomic Redis SETNX locks for every requested seat
        List<SeatLockRequest.SeatSelection> acquiredRedisLocks = new ArrayList<>();
        try {
            for (SeatLockRequest.SeatSelection selection : orderedSeats) {
                RedisLockAndCacheService.LockAcquireStatus status = redisService.acquireSeatHold(
                        request.trainNo(), request.journeyDate(), selection.coach(), selection.seatNo(), lockId);

                if (status == RedisLockAndCacheService.LockAcquireStatus.ALREADY_LOCKED) {
                    throw new SeatAlreadyLockedException(
                            "Seat " + selection.coach() + "-" + selection.seatNo()
                                    + " is currently being booked by another user. Please choose another seat.");
                }
                if (status == RedisLockAndCacheService.LockAcquireStatus.ACQUIRED) {
                    acquiredRedisLocks.add(selection);
                }
            }

            // 5. Tier 2: Row-level @Version optimistic lock update in DB (short-lived transaction)
            SeatLockResponse response = transactionTemplate.execute(txStatus ->
                    persistSeatHolds(request, orderedSeats, lockId, segmentMask, ttlSeconds));

            // 6. Evict stale L1 search availability cache
            redisService.evictSearchCachesForDate(request.journeyDate());
            activeBookingHoldTimers.put(request.bookingId(), response.lockExpiresAt());

            log.info("[inventory-service] Locked {} seat(s) lockId={} bookingId={} train={} date={} expiresAt={}",
                    orderedSeats.size(), lockId, request.bookingId(), request.trainNo(),
                    request.journeyDate(), response.lockExpiresAt());
            return response;

        } catch (RuntimeException ex) {
            // Rollback all Tier 1 Redis locks immediately on any DB/optimistic-lock/validation failure
            for (SeatLockRequest.SeatSelection held : acquiredRedisLocks) {
                redisService.releaseSeatHold(
                        request.trainNo(), request.journeyDate(), held.coach(), held.seatNo(), lockId);
            }
            throw ex;
        }
    }

    private SeatLockResponse persistSeatHolds(
            SeatLockRequest request,
            List<SeatLockRequest.SeatSelection> orderedSeats,
            String lockId,
            long requestedSegmentMask,
            long ttlSeconds) {

        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(ttlSeconds);

        QuotaInventory quotaInventory = quotaInventoryRepository
                .findByTrainNoAndJourneyDateAndTravelClassAndQuota(
                        request.trainNo(), request.journeyDate(), request.travelClass(), request.quota())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Quota inventory not found for train " + request.trainNo()
                                + " on " + request.journeyDate()
                                + " (" + request.travelClass() + "/" + request.quota() + ")"));

        List<SeatAllocation> seatsToSave = new ArrayList<>();
        List<SeatLockResponse.LockedSeatDto> lockedSeatDtos = new ArrayList<>();
        int reclaimedExpiredHolds = 0;

        for (SeatLockRequest.SeatSelection selection : orderedSeats) {
            SeatAllocation seat = seatAllocationRepository
                    .findByTrainNoAndJourneyDateAndCoachAndSeatNo(
                            request.trainNo(), request.journeyDate(), selection.coach(), selection.seatNo())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Seat " + selection.coach() + "-" + selection.seatNo()
                                    + " not found for train " + request.trainNo() + " on " + request.journeyDate()));

            if (seat.getTravelClass() != request.travelClass() || seat.getQuota() != request.quota()) {
                throw new BusinessRuleException(
                        "Seat " + selection.coach() + "-" + selection.seatNo()
                                + " does not belong to " + request.travelClass() + "/" + request.quota());
            }

            // Reclaim expired DB hold if sweeper hasn't run yet
            if (seat.isHoldExpired(now)) {
                reclaimedExpiredHolds++;
                seat.setStatus(seat.getSegmentMask() == 0L ? SeatStatus.AVAILABLE : SeatStatus.BOOKED);
                seat.setPendingSegmentMask(0L);
                seat.setLockId(null);
                seat.setActiveBookingId(null);
                seat.setLockedByUserId(null);
                seat.setLockExpiresAt(null);
            }

            if (seat.getStatus() == SeatStatus.HELD) {
                throw new SeatAlreadyLockedException(
                        "Seat " + selection.coach() + "-" + selection.seatNo()
                                + " is currently held by another booking until " + seat.getLockExpiresAt());
            }

            // Bitwise intermediate-station segment availability check
            if (!SegmentBitmaskUtil.isAvailableForSegments(seat.getSegmentMask(), requestedSegmentMask)) {
                throw new SeatAlreadyLockedException(
                        "Seat " + selection.coach() + "-" + selection.seatNo()
                                + " is already booked for an overlapping route segment.");
            }

            seat.setStatus(SeatStatus.HELD);
            seat.setLockId(lockId);
            seat.setActiveBookingId(request.bookingId());
            seat.setLockedByUserId(request.userId());
            seat.setPendingSegmentMask(requestedSegmentMask);
            seat.setLockExpiresAt(expiresAt);

            seatsToSave.add(seat);
            lockedSeatDtos.add(new SeatLockResponse.LockedSeatDto(
                    seat.getCoach(), seat.getSeatNo(), seat.getBerthType(), SeatStatus.HELD));
        }

        int netNewlyHeld = seatsToSave.size() - reclaimedExpiredHolds;
        quotaInventory.setHeldSeats(Math.max(0, quotaInventory.getHeldSeats() + netNewlyHeld));
        quotaInventory.setAvailableSeats(Math.max(0, quotaInventory.getAvailableSeats() - netNewlyHeld));
        quotaInventory.setSegmentMask(
                SegmentBitmaskUtil.occupySegments(quotaInventory.getSegmentMask(), requestedSegmentMask));

        seatAllocationRepository.saveAll(seatsToSave);
        quotaInventoryRepository.save(quotaInventory);

        eventProducer.publishInventoryUpdated(quotaInventory, "SEAT_HELD", request.bookingId());

        return new SeatLockResponse(
                lockId,
                request.bookingId(),
                request.trainNo(),
                request.journeyDate(),
                request.fromStation().toUpperCase(),
                request.toStation().toUpperCase(),
                request.travelClass(),
                request.quota(),
                requestedSegmentMask,
                expiresAt,
                ttlSeconds,
                lockedSeatDtos
        );
    }

    // =========================================================================
    // DELETE /api/v1/inventory/lock/{lockId} - Instant Lock Release
    // =========================================================================

    @Transactional
    public void releaseLock(String lockId, String reason) {
        List<SeatAllocation> seats = seatAllocationRepository.findByLockId(lockId);
        if (seats.isEmpty()) {
            log.info("[inventory-service] releaseLock called for lockId={} but no active seats found (already released)", lockId);
            return;
        }
        releaseSeatAllocations(seats, lockId, reason);
    }

    @Transactional
    public void releaseLocksByBookingId(String bookingId, String reason) {
        List<SeatAllocation> seats = seatAllocationRepository.findByActiveBookingId(bookingId).stream()
                .filter(s -> s.getStatus() == SeatStatus.HELD)
                .toList();
        if (seats.isEmpty()) {
            log.info("[inventory-service] releaseLocksByBookingId called for bookingId={} but no HELD seats found", bookingId);
            return;
        }
        String lockId = seats.get(0).getLockId();
        releaseSeatAllocations(seats, lockId, reason);
    }

    private void releaseSeatAllocations(List<SeatAllocation> seats, String lockId, String reason) {
        List<SeatAllocation> heldSeats = seats.stream()
                .filter(s -> s.getStatus() == SeatStatus.HELD)
                .toList();
        if (heldSeats.isEmpty()) {
            return;
        }

        SeatAllocation first = heldSeats.get(0);
        String bookingId = first.getActiveBookingId();
        String trainNo = first.getTrainNo();
        LocalDate journeyDate = first.getJourneyDate();
        TravelClass travelClass = first.getTravelClass();
        QuotaType quota = first.getQuota();

        List<String> releasedSeatLabels = new ArrayList<>();
        for (SeatAllocation seat : heldSeats) {
            redisService.releaseSeatHold(trainNo, journeyDate, seat.getCoach(), seat.getSeatNo(), seat.getLockId());
            seat.setStatus(seat.getSegmentMask() == 0L ? SeatStatus.AVAILABLE : SeatStatus.BOOKED);
            seat.setPendingSegmentMask(0L);
            seat.setLockId(null);
            seat.setActiveBookingId(null);
            seat.setLockedByUserId(null);
            seat.setLockExpiresAt(null);
            releasedSeatLabels.add(seat.getCoach() + "-" + seat.getSeatNo());
        }

        seatAllocationRepository.saveAll(heldSeats);

        quotaInventoryRepository.findByTrainNoAndJourneyDateAndTravelClassAndQuota(
                trainNo, journeyDate, travelClass, quota).ifPresent(qi -> {
            int count = heldSeats.size();
            qi.setHeldSeats(Math.max(0, qi.getHeldSeats() - count));
            qi.setAvailableSeats(Math.min(qi.getTotalSeats(), qi.getAvailableSeats() + count));
            quotaInventoryRepository.save(qi);
            eventProducer.publishInventoryUpdated(qi, reason, bookingId);
        });

        eventProducer.publishSeatReleased(
                lockId, bookingId, trainNo, journeyDate, travelClass, quota, releasedSeatLabels, reason);

        if (bookingId != null) {
            activeBookingHoldTimers.remove(bookingId);
        }
        redisService.evictSearchCachesForDate(journeyDate);

        log.info("[inventory-service] Released {} seat(s) lockId={} bookingId={} reason={} seats={}",
                heldSeats.size(), lockId, bookingId, reason, releasedSeatLabels);
    }

    // =========================================================================
    // POST /api/v1/inventory/confirm/{lockId} - Confirm HELD -> BOOKED
    // =========================================================================

    public SeatConfirmResponse confirmLock(String lockId, SeatConfirmRequest request) {
        List<SeatAllocation> initialLookup = seatAllocationRepository.findByLockId(lockId);
        if (initialLookup.isEmpty()) {
            throw new ResourceNotFoundException("Active seat lock not found: " + lockId);
        }

        String bookingId = (request != null && request.bookingId() != null && !request.bookingId().isBlank())
                ? request.bookingId()
                : initialLookup.get(0).getActiveBookingId();

        // Verify booking directly from booking-service (source of truth) outside DB transaction
        if (bookingId != null && !bookingId.isBlank()) {
            verificationClient.verifyBookingForConfirmation(bookingId);
        }

        SeatConfirmResponse response = transactionTemplate.execute(txStatus ->
                persistSeatConfirmation(lockId, bookingId));

        if (response != null) {
            redisService.evictSearchCachesForDate(response.journeyDate());
            if (bookingId != null) {
                activeBookingHoldTimers.remove(bookingId);
            }
        }
        return response;
    }

    private SeatConfirmResponse persistSeatConfirmation(String lockId, String bookingId) {
        Instant now = Instant.now();
        List<SeatAllocation> seats = seatAllocationRepository.findByLockId(lockId);
        if (seats.isEmpty()) {
            throw new ResourceNotFoundException("Active seat lock not found: " + lockId);
        }

        SeatAllocation first = seats.get(0);
        String trainNo = first.getTrainNo();
        LocalDate journeyDate = first.getJourneyDate();
        TravelClass travelClass = first.getTravelClass();
        QuotaType quota = first.getQuota();

        long combinedConfirmedMask = 0L;
        List<SeatLockResponse.LockedSeatDto> confirmedSeatDtos = new ArrayList<>();

        for (SeatAllocation seat : seats) {
            if (seat.getStatus() != SeatStatus.HELD) {
                throw new BusinessRuleException(
                        "Seat " + seat.getCoach() + "-" + seat.getSeatNo() + " is not in HELD state");
            }
            if (seat.isHoldExpired(now)) {
                throw new SeatAlreadyLockedException(
                        "Seat lock " + lockId + " expired at " + seat.getLockExpiresAt() + ". Please re-select seats.");
            }

            long pendingMask = seat.getPendingSegmentMask();
            seat.setSegmentMask(SegmentBitmaskUtil.occupySegments(seat.getSegmentMask(), pendingMask));
            seat.setPendingSegmentMask(0L);
            seat.setStatus(SeatStatus.BOOKED);
            seat.setLockId(null);
            seat.setLockExpiresAt(null);
            if (bookingId != null) {
                seat.setActiveBookingId(bookingId);
            }
            combinedConfirmedMask |= pendingMask;

            redisService.releaseSeatHold(trainNo, journeyDate, seat.getCoach(), seat.getSeatNo(), lockId);
            confirmedSeatDtos.add(new SeatLockResponse.LockedSeatDto(
                    seat.getCoach(), seat.getSeatNo(), seat.getBerthType(), SeatStatus.BOOKED));
        }

        seatAllocationRepository.saveAll(seats);

        final long finalMask = combinedConfirmedMask;
        quotaInventoryRepository.findByTrainNoAndJourneyDateAndTravelClassAndQuota(
                trainNo, journeyDate, travelClass, quota).ifPresent(qi -> {
            int count = seats.size();
            qi.setHeldSeats(Math.max(0, qi.getHeldSeats() - count));
            qi.setBookedSeats(qi.getBookedSeats() + count);
            qi.setSegmentMask(SegmentBitmaskUtil.occupySegments(qi.getSegmentMask(), finalMask));
            quotaInventoryRepository.save(qi);
            eventProducer.publishInventoryUpdated(qi, "BOOKING_CONFIRMED", bookingId);
        });

        log.info("[inventory-service] Confirmed {} seat(s) lockId={} bookingId={} train={} date={}",
                seats.size(), lockId, bookingId, trainNo, journeyDate);

        return new SeatConfirmResponse(
                lockId,
                bookingId,
                trainNo,
                journeyDate,
                SeatStatus.BOOKED,
                now,
                confirmedSeatDtos
        );
    }

    // =========================================================================
    // Scheduled Expiry Sweeper (Automatic 5-minute Timeout Release)
    // =========================================================================

    @Scheduled(fixedDelayString = "${app.inventory.lock-expiry-sweep-ms:30000}")
    public void sweepExpiredSeatLocks() {
        Instant now = Instant.now();

        // Check local booking hold timers first and prune expired entries
        activeBookingHoldTimers.entrySet().removeIf(entry -> entry.getValue().isAfter(now));

        List<SeatAllocation> expired = seatAllocationRepository.findByStatusAndLockExpiresAtBefore(SeatStatus.HELD, now);
        if (expired.isEmpty()) {
            return;
        }

        Map<String, List<SeatAllocation>> byLockId = expired.stream()
                .collect(Collectors.groupingBy(s -> s.getLockId() != null ? s.getLockId() : "EXPIRED-" + s.getId()));

        for (Map.Entry<String, List<SeatAllocation>> entry : byLockId.entrySet()) {
            try {
                transactionTemplate.executeWithoutResult(tx ->
                        releaseSeatAllocations(entry.getValue(), entry.getKey(), "LOCK_EXPIRED"));
            } catch (Exception ex) {
                log.warn("[inventory-service] Failed to sweep expired lockId={}: {}", entry.getKey(), ex.getMessage());
            }
        }
    }

    public void registerBookingTimer(BookingInitiatedEvent event) {
        Instant expiry = event.expiresAt() != null
                ? event.expiresAt()
                : Instant.now().plusSeconds(properties.getSeatLockTtlSeconds());
        activeBookingHoldTimers.put(event.bookingId(), expiry);
        log.info("[inventory-service] Registered local hold timer bookingId={} lockId={} expiresAt={}",
                event.bookingId(), event.lockId(), expiry);
    }

    // =========================================================================
    // Availability & Coach-Map Queries
    // =========================================================================

    @Transactional(readOnly = true)
    public QuotaAvailabilityResponse getQuotaAvailability(
            String trainNo, LocalDate journeyDate, TravelClass travelClass) {
        List<QuotaInventory> quotas = quotaInventoryRepository
                .findByTrainNoAndJourneyDateAndTravelClass(trainNo, journeyDate, travelClass);
        if (quotas.isEmpty()) {
            throw new ResourceNotFoundException(
                    "No inventory found for train " + trainNo + " on " + journeyDate + " class " + travelClass);
        }

        boolean redisHealthy = redisService.isRedisHealthy();
        List<AvailabilityDto> dtos = quotas.stream()
                .map(qi -> {
                    String statusLabel = qi.getAvailableSeats() > 0
                            ? "AVAILABLE-" + qi.getAvailableSeats()
                            : "WL-" + (qi.getWaitlistCount() + 1);
                    return new AvailabilityDto(
                            qi.getTravelClass(),
                            qi.getQuota(),
                            qi.getAvailableSeats(),
                            qi.getHeldSeats(),
                            qi.getWaitlistCount(),
                            statusLabel,
                            redisHealthy
                    );
                })
                .toList();

        return new QuotaAvailabilityResponse(trainNo, journeyDate, travelClass, dtos);
    }

    @Transactional(readOnly = true)
    public CoachMapResponse getCoachMap(
            String trainNo, LocalDate journeyDate, String fromStation, String toStation) {
        List<SeatAllocation> seats = seatAllocationRepository
                .findByTrainNoAndJourneyDateOrderByCoachAscSeatNoAsc(trainNo, journeyDate);
        if (seats.isEmpty()) {
            throw new ResourceNotFoundException(
                    "No coach layout found for train " + trainNo + " on " + journeyDate);
        }

        long requestedMask = (fromStation != null && !fromStation.isBlank()
                && toStation != null && !toStation.isBlank())
                ? resolveSegmentMask(trainNo, fromStation.trim().toUpperCase(), toStation.trim().toUpperCase())
                : Long.MAX_VALUE;

        Instant now = Instant.now();
        boolean accurate = true;

        Map<String, List<SeatAllocation>> byCoach = seats.stream()
                .collect(Collectors.groupingBy(SeatAllocation::getCoach, LinkedHashMap::new, Collectors.toList()));

        List<CoachLayoutDto> coachDtos = new ArrayList<>();
        for (Map.Entry<String, List<SeatAllocation>> entry : byCoach.entrySet()) {
            List<SeatAllocation> coachSeats = entry.getValue();
            SeatAllocation sample = coachSeats.get(0);
            int availableCount = 0;
            List<BerthSeatDto> berthDtos = new ArrayList<>();

            for (SeatAllocation seat : coachSeats) {
                Optional<Boolean> redisHeld = redisService.isSeatHeldInRedis(
                        trainNo, journeyDate, seat.getCoach(), seat.getSeatNo());
                if (redisHeld.isEmpty()) {
                    accurate = false;
                }

                boolean activeDbHold = seat.getStatus() == SeatStatus.HELD && !seat.isHoldExpired(now);
                boolean segmentBooked = !SegmentBitmaskUtil.isAvailableForSegments(seat.getSegmentMask(), requestedMask);

                SeatStatus effectiveStatus;
                boolean selectable;
                if (activeDbHold || Boolean.TRUE.equals(redisHeld.orElse(false))) {
                    effectiveStatus = SeatStatus.HELD;
                    selectable = false;
                } else if (segmentBooked) {
                    effectiveStatus = SeatStatus.BOOKED;
                    selectable = false;
                } else {
                    effectiveStatus = SeatStatus.AVAILABLE;
                    selectable = true;
                    availableCount++;
                }

                berthDtos.add(new BerthSeatDto(
                        seat.getSeatNo(),
                        seat.getBerthType(),
                        effectiveStatus,
                        selectable,
                        seat.getLockExpiresAt()
                ));
            }
            coachDtos.add(new CoachLayoutDto(
                    entry.getKey(),
                    sample.getTravelClass(),
                    sample.getQuota(),
                    coachSeats.size(),
                    availableCount,
                    berthDtos
            ));
        }

        return new CoachMapResponse(
                trainNo,
                journeyDate,
                fromStation,
                toStation,
                accurate,
                coachDtos
        );
    }

    // ============================================================================
// Waitlist APIs
// ============================================================================

    @Transactional
    public WaitlistResponse addToWaitlist(WaitlistRequest request) {
        if (waitlistRepository.findByPnr(request.pnr()).isPresent()) {
            throw new BusinessRuleException("Waitlist entry already exists for PNR: " + request.pnr());
        }

        QuotaInventory quotaInventory = quotaInventoryRepository
                .findForUpdate(
                        request.trainNo(), request.journeyDate(), request.travelClass(), request.quota())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Quota inventory not found for train " + request.trainNo() + " on " + request.journeyDate()));

        int nextPosition = waitlistRepository.findMaxPosition(
                request.trainNo(), request.journeyDate(), request.travelClass(), request.quota()) + 1;

        Waitlist entry = Waitlist.builder()
                .pnr(request.pnr())
                .bookingId(request.bookingId())
                .userId(request.userId())
                .passengerId(request.passengerId())
                .trainNo(request.trainNo())
                .journeyDate(request.journeyDate())
                .fromStation(request.fromStation().trim().toUpperCase())
                .toStation(request.toStation().trim().toUpperCase())
                .travelClass(request.travelClass())
                .quota(request.quota())
                .waitlistPosition(nextPosition)
                .status(WaitlistStatus.WAITING)
                .build();

        Waitlist saved = waitlistRepository.save(entry);
        quotaInventory.setWaitlistCount(quotaInventory.getWaitlistCount() + 1);
        quotaInventoryRepository.save(quotaInventory);

        eventProducer.publishInventoryUpdated(quotaInventory, "WAITLIST_ADDED", request.bookingId());
        redisService.evictSearchCachesForDate(request.journeyDate());

        log.info("[inventory-service] Added PNR={} to waitlist position={} train={} date={}",
                saved.getPnr(), saved.getWaitlistPosition(), saved.getTrainNo(), saved.getJourneyDate());

        return WaitlistResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public WaitlistResponse getWaitlistByPnr(String pnr) {
        Waitlist entry = waitlistRepository.findByPnr(pnr)
                .orElseThrow(() -> new ResourceNotFoundException("Waitlist entry not found for PNR: " + pnr));
        return WaitlistResponse.from(entry);
    }

// ============================================================================
// Helper
// ============================================================================

    private long resolveSegmentMask(String trainNo, String fromStation, String toStation) {
        RouteStop fromStop = routeStopRepository.findByTrainNoAndStationCode(trainNo, fromStation)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Station " + fromStation + " is not on route of train " + trainNo));

        RouteStop toStop = routeStopRepository.findByTrainNoAndStationCode(trainNo, toStation)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Station " + toStation + " is not on route of train " + trainNo));

        if (fromStop.getStopOrder() >= toStop.getStopOrder()) {
            throw new BusinessRuleException("fromStation must precede toStation on train " + trainNo);
        }

        return SegmentBitmaskUtil.buildSegmentMask(fromStop.getStopOrder(), toStop.getStopOrder());
    }
}
