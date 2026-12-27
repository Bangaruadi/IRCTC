package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.client.BookingDownstreamClient;
import com.an.cob.ms.rail.config.BookingProperties;
import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.*;
import com.an.cob.ms.rail.exception.BookingStateException;
import com.an.cob.ms.rail.exception.BusinessRuleException;
import com.an.cob.ms.rail.exception.IdempotencyConflictException;
import com.an.cob.ms.rail.exception.PaymentServiceUnavailableException;
import com.an.cob.ms.rail.repository.*;
import com.an.cob.ms.rail.util.PnrLuhnUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.errors.ResourceNotFoundException;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    private static final String PRODUCER_NAME = "booking-service";
    private static final String CORRELATION_ID_KEY = "X-Correlation-ID";
    private static final String EVENT_BOOKING_INITIATED = "BookingInitiated";
    private static final String EVENT_BOOKING_CONFIRMED = "BookingConfirmed";
    private static final String EVENT_BOOKING_FAILED = "BookingFailed";
    private static final String EVENT_SEAT_LOCK_EXPIRED = "SeatLockExpired";
    private static final long PNR_BASE_OFFSET = 210_000_000L;

    private final BookingRepository bookingRepository;
    private final BookingIdempotencyRepository idempotencyRepository;
    private final BookingStatusHistoryRepository statusHistoryRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final PnrSequenceRepository pnrSequenceRepository;
    private final BookingDownstreamClient downstreamClient;
    private final BookingRedisService bookingRedisService;
    private final BookingProperties bookingProperties;
    private final ObjectMapper objectMapper;
    private final PlatformTransactionManager transactionManager;

    @Value("${app.kafka.topics.booking-events:booking-events}")
    private String bookingEventsTopic;

    // =========================================================================
    // POST /api/v1/bookings/initiate - Idempotent Initiation + Lock + Payment
    // =========================================================================

    public BookingResponse initiateBooking(
            String userId,
            String idempotencyKey,
            CreateBookingRequest request) {
        validateBookingRequest(request);

        String trimmedKey = idempotencyKey.trim();
        String requestHash = computeRequestHash(request);
        BookingIdempotencyId idemId = new BookingIdempotencyId(userId, trimmedKey);

        Optional<BookingResponse> replayed = checkOrReserveIdempotency(idemId, requestHash);
        if (replayed.isPresent()) {
            return replayed.get();
        }

        String bookingId = UUID.randomUUID().toString();
        SeatLockResponse lockResponse = null;

        try {
            List<String> savedPassengerIds = request.passengers().stream()
                    .map(BookingPassengerDto::passengerId)
                    .filter(id -> id != null && !id.isBlank())
                    .distinct()
                    .toList();

            Map<String, PassengerResponse> verifiedPassengers =
                    downstreamClient.verifyAndFetchUserPassengers(userId, savedPassengerIds);
            validateTatkalValidProofs(request, verifiedPassengers);

            SeatLockRequest lockRequest = new SeatLockRequest(
                    bookingId,
                    userId,
                    request.trainNo().trim(),
                    request.journeyDate(),
                    request.fromStation().trim().toUpperCase(),
                    request.toStation().trim().toUpperCase(),
                    request.classCode(),
                    request.quota(),
                    savedPassengerIds,
                    request.seats()
            );

            lockResponse = downstreamClient.lockSeats(lockRequest);
            final SeatLockResponse acquiredLock = lockResponse;
            BookingResponse persisted = executeInNewTransaction(() -> persistInitiatedBooking(
                    bookingId, userId, idemId, request, acquiredLock));

            bookingRedisService.cacheIdempotentBookingId(userId, trimmedKey, persisted.bookingId());

            PaymentInitiateResponse paymentResp = downstreamClient.initiatePayment(
                    new PaymentInitiateRequest(
                            persisted.bookingId(),
                            userId,
                            persisted.amount(),
                            "INR",
                            persisted.expiresAt()
                    ));

            BookingResponse withPayment = executeInNewTransaction(() -> attachPaymentDetails(
                    persisted.bookingId(), paymentResp));

            if (paymentResp.gatewayUrl() != null) {
                bookingRedisService.cacheBookingSession(persisted.bookingId(), paymentResp.gatewayUrl());
            }
            return withPayment;
        } catch (PaymentServiceUnavailableException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            if (lockResponse != null && lockResponse.lockId() != null) {
                log.warn("[booking-service] Compensating seat lock lockId={} after initiation failure for bookingId={}",
                        lockResponse.lockId(), bookingId);
                downstreamClient.releaseLock(lockResponse.lockId());
            }
            markIdempotencyFailed(idemId);
            throw ex;
        }
    }

    private Optional<BookingResponse> checkOrReserveIdempotency(
            BookingIdempotencyId idemId,
            String requestHash) {
        Optional<String> cachedBookingId = bookingRedisService.getIdempotentBookingId(
                idemId.getUserId(), idemId.getIdempotencyKey());
        if (cachedBookingId.isPresent()) {
            Optional<BookingIdempotency> dbIdem = idempotencyRepository.findById(idemId);
            if (dbIdem.isPresent()) {
                if (!dbIdem.get().getRequestHash().equals(requestHash)) {
                    throw new IdempotencyConflictException(
                            "Idempotency-Key " + idemId.getIdempotencyKey()
                                    + " was already used with a different booking payload");
                }
                Optional<Booking> existing = bookingRepository.findById(cachedBookingId.get());
                if (existing.isPresent()) {
                    log.info("[booking-service] Redis+DB idempotent replay returning bookingId={}",
                            existing.get().getBookingId());
                    return Optional.of(toResponse(existing.get()));
                }
            }
        }

        try {
            return executeInNewTransaction(() -> {
                Optional<BookingIdempotency> existingOpt = idempotencyRepository.findById(idemId);
                if (existingOpt.isPresent()) {
                    BookingIdempotency existing = existingOpt.get();
                    if (!existing.getRequestHash().equals(requestHash)) {
                        throw new IdempotencyConflictException(
                                "Idempotency-Key " + idemId.getIdempotencyKey()
                                        + " was already used with a different booking payload");
                    }
                    if (existing.getStatus() == IdempotencyStatus.COMPLETED && existing.getBookingId() != null) {
                        Booking existingBooking = bookingRepository.findById(existing.getBookingId())
                                .orElseThrow(() -> new ResourceNotFoundException(
                                        "Booking not found for idempotency record: " + existing.getBookingId()));
                        log.info("[booking-service] Idempotent replay returning existing bookingId={} for key={}",
                                existingBooking.getBookingId(), idemId.getIdempotencyKey());
                        return Optional.of(toResponse(existingBooking));
                    }
                    if (existing.getStatus() == IdempotencyStatus.IN_PROGRESS) {
                        throw new IdempotencyConflictException(
                                "A booking request with Idempotency-Key " + idemId.getIdempotencyKey()
                                        + " is currently being processed");
                    }
                    existing.setStatus(IdempotencyStatus.IN_PROGRESS);
                    existing.setBookingId(null);
                    idempotencyRepository.saveAndFlush(existing);
                    return Optional.empty();
                }

                BookingIdempotency reservation = BookingIdempotency.builder()
                        .userId(idemId.getUserId())
                        .idempotencyKey(idemId.getIdempotencyKey())
                        .requestHash(requestHash)
                        .status(IdempotencyStatus.IN_PROGRESS)
                        .build();
                idempotencyRepository.saveAndFlush(reservation);
                return Optional.empty();
            });
        } catch (DataIntegrityViolationException ex) {
            throw new IdempotencyConflictException(
                    "Concurrent duplicate request detected for Idempotency-Key " + idemId.getIdempotencyKey() + " ");
        }
    }

    private BookingResponse persistInitiatedBooking(
            String bookingId,
            String userId,
            BookingIdempotencyId idemId,
            CreateBookingRequest request,
            SeatLockResponse lockResponse) {
        Instant expiresAt = lockResponse.lockExpiresAt() != null
                ? lockResponse.lockExpiresAt()
                : Instant.now().plusSeconds(bookingProperties.getSeatHoldTtlSeconds());

        Booking booking = Booking.builder()
                .bookingId(bookingId)
                .userId(userId)
                .trainNo(request.trainNo().trim())
                .journeyDate(request.journeyDate())
                .fromStation(request.fromStation().trim().toUpperCase())
                .toStation(request.toStation().trim().toUpperCase())
                .classCode(request.classCode())
                .quota(request.quota())
                .lockId(lockResponse.lockId())
                .status(BookingStatus.PENDING)
                .paymentStatus("INITIATING")
                .amount(request.amount())
                .expiresAt(expiresAt)
                .build();

        List<SeatLockResponse.LockedSeatDto> lockedSeats = lockResponse.lockedSeats() != null
                ? lockResponse.lockedSeats()
                : List.of();

        for (int i = 0; i < request.passengers().size(); i++) {
            BookingPassengerDto pDto = request.passengers().get(i);
            String assignedSeat = i < lockedSeats.size()
                    ? lockedSeats.get(i).coach() + "-" + lockedSeats.get(i).seatNo()
                    : request.seats().get(i).coach() + "-" + request.seats().get(i).seatNo();

            BookingPassenger passenger = BookingPassenger.builder()
                    .savedPassengerId(pDto.passengerId())
                    .name(pDto.name().trim())
                    .age(pDto.age())
                    .gender(pDto.gender())
                    .berthPreference(pDto.berthPreference())
                    .seatNo(assignedSeat)
                    .passengerStatus(PassengerBookingStatus.CNF)
                    .build();
            booking.addPassenger(passenger);
        }

        Booking saved = bookingRepository.save(booking);
        recordStatusHistory(saved.getBookingId(), null, BookingStatus.PENDING, "BOOKING_INITIATED");

        BookingInitiatedEvent initiatedPayload = new BookingInitiatedEvent(
                saved.getBookingId(),
                saved.getUserId(),
                saved.getLockId(),
                saved.getTrainNo(),
                saved.getJourneyDate(),
                saved.getAmount(),
                saved.getExpiresAt()
        );
        enqueueOutboxEvent(saved.getBookingId(), EVENT_BOOKING_INITIATED, initiatedPayload);

        BookingIdempotency idem = idempotencyRepository.findById(idemId).orElseThrow();
        idem.setBookingId(saved.getBookingId());
        idem.setStatus(IdempotencyStatus.COMPLETED);
        idempotencyRepository.save(idem);

        log.info("[booking-service] Initiated bookingId={} userId={} lockId={} trainNo={} expiresAt={}",
                saved.getBookingId(), userId, saved.getLockId(), saved.getTrainNo(), saved.getExpiresAt());
        return toResponse(saved);
    }

    private BookingResponse attachPaymentDetails(String bookingId, PaymentInitiateResponse paymentResp) {
        Booking booking = findBookingEntityOrThrow(bookingId);
        booking.setPaymentId(paymentResp.paymentId());
        booking.setPaymentGatewayUrl(paymentResp.gatewayUrl());
        booking.setPaymentStatus(paymentResp.status() != null ? paymentResp.status() : "PENDING");
        return toResponse(bookingRepository.save(booking));
    }

    private void markIdempotencyFailed(BookingIdempotencyId idemId) {
        try {
            executeInNewTransaction(() -> {
                idempotencyRepository.findById(idemId).ifPresent(idem -> {
                    if (idem.getStatus() == IdempotencyStatus.IN_PROGRESS) {
                        idem.setStatus(IdempotencyStatus.FAILED);
                        idempotencyRepository.save(idem);
                    }
                });
                return null;
            });
        } catch (Exception ex) {
            log.warn("[booking-service] Failed to mark idempotency FAILED for key={}: {}",
                    idemId.getIdempotencyKey(), ex.getMessage());
        }
    }

    // =========================================================================
    // GET /api/v1/bookings/{bookingId} & GET /api/v1/bookings/user/{userId}
    // =========================================================================

    @Transactional(readOnly = true)
    public Booking findBookingEntityOrThrow(String bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found: " + bookingId));
    }

    @Transactional(readOnly = true)
    public Booking findBookingByPnrOrThrow(String pnr) {
        if (!PnrLuhnUtil.isValid(pnr)) {
            throw new BusinessRuleException("Invalid 10-digit PNR checksum: " + pnr);
        }
        return bookingRepository.findByPnr(pnr)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found for PNR: " + pnr));
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(String bookingId) {
        return toResponse(findBookingEntityOrThrow(bookingId));
    }

    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> getUserBookings(String userId, int page, int size) {
        return getUserBookings(userId, null, null, null, null, page, size);
    }

    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> getUserBookings(
            String userId,
            BookingStatus status,
            String trainNo,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String normalizedTrain = (trainNo != null && !trainNo.isBlank()) ? trainNo.trim() : null;
        Page<Booking> result = bookingRepository.searchUserBookings(
                userId, status, normalizedTrain, fromDate, toDate, PageRequest.of(safePage, safeSize));
        return PageResponse.from(result.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getUpcomingBookings(String userId) {
        return bookingRepository
                .findByUserIdAndStatusAndJourneyDateGreaterThanEqualOrderByJourneyDateAsc(
                        userId, BookingStatus.CONFIRMED, LocalDate.now())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BookingPassengerDto> getBookingPassengers(String bookingId) {
        Booking booking = findBookingEntityOrThrow(bookingId);
        return mapPassengers(booking);
    }

    @Transactional(readOnly = true)
    public TicketUriResponse getTicketPresignedUrl(String bookingId) {
        Booking booking = findBookingEntityOrThrow(bookingId);
        if (booking.getStatus() != BookingStatus.CONFIRMED || booking.getPnr() == null) {
            throw new BookingStateException(
                    "E-ticket PDF is only available for CONFIRMED bookings (current status: " + booking.getStatus() + ")");
        }

        String s3Key = booking.getTicketS3Key() != null
                ? booking.getTicketS3Key()
                : buildTicketS3Key(booking);
        Instant urlExpiry = Instant.now().plusSeconds(bookingProperties.getTicketPresignedTtlSeconds());
        String signature = computeShortSignature(s3Key + ":" + urlExpiry.getEpochSecond());
        String presignedUrl = bookingProperties.getTicketsS3BaseUrl() + "/" + s3Key
                + "?X-Amz-Expires=" + bookingProperties.getTicketPresignedTtlSeconds()
                + "&X-Amz-Signature=" + signature;

        return new TicketUriResponse(
                booking.getBookingId(),
                booking.getPnr(),
                "READY",
                s3Key,
                presignedUrl,
                urlExpiry
        );
    }

    @Transactional(readOnly = true)
    public PaymentStatusResponse getPaymentStatus(String bookingId) {
        Booking booking = findBookingEntityOrThrow(bookingId);
        long remaining = booking.getStatus() == BookingStatus.PENDING
                ? Math.max(0L, Duration.between(Instant.now(), booking.getExpiresAt()).getSeconds())
                : 0L;

        return new PaymentStatusResponse(
                booking.getBookingId(),
                booking.getStatus(),
                booking.getPaymentId(),
                booking.getPaymentStatus(),
                booking.getPaymentGatewayUrl(),
                booking.getAmount(),
                booking.getPnr(),
                booking.getExpiresAt(),
                remaining
        );
    }

    @Transactional(readOnly = true)
    public UserBookingHistorySummaryDto getUserBookingHistorySummary(String userId) {
        long total = bookingRepository.countByUserId(userId);
        long upcoming = bookingRepository.countByUserIdAndStatusAndJourneyDateGreaterThanEqual(
                userId, BookingStatus.CONFIRMED, LocalDate.now());
        Optional<Booking> lastConfirmed = bookingRepository
                .findTopByUserIdAndStatusOrderByCreatedAtDesc(userId, BookingStatus.CONFIRMED);

        return new UserBookingHistorySummaryDto(
                userId,
                total,
                upcoming,
                lastConfirmed.map(Booking::getPnr).orElse(null),
                lastConfirmed.map(Booking::getJourneyDate).orElse(null),
                false
        );
    }

    // =========================================================================
    // POST /api/v1/bookings/{bookingId}/abort - Manual User Cancellation
    // =========================================================================

    public BookingResponse abortBooking(String bookingId) {
        Booking booking = findBookingEntityOrThrow(bookingId);
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BookingStateException(
                    "Booking " + bookingId + " cannot be aborted from status " + booking.getStatus());
        }

        // Release inventory hold outside DB transaction
        if (booking.getLockId() != null) {
            downstreamClient.releaseLock(booking.getLockId());
        }
        bookingRedisService.evictBookingSession(bookingId);

        return executeInNewTransaction(() -> {
            Booking fresh = findBookingEntityOrThrow(bookingId);
            assertTransition(fresh, BookingStatus.ABORTED);
            BookingStatus previous = fresh.getStatus();
            fresh.setStatus(BookingStatus.ABORTED);
            fresh.setPaymentStatus("ABORTED");
            fresh.getPassengers().forEach(p -> p.setPassengerStatus(PassengerBookingStatus.CANCELLED));
            Booking saved = bookingRepository.save(fresh);

            recordStatusHistory(saved.getBookingId(), previous, BookingStatus.ABORTED, "USER_ABORTED");
            enqueueBookingFailed(saved, "USER_ABORTED");

            log.info("[booking-service] Aborted bookingId={} lockId={}", saved.getBookingId(), saved.getLockId());
            return toResponse(saved);
        });
    }

    // =========================================================================
    // Kafka Event Handlers: PaymentSuccess & PaymentFailed
    // =========================================================================

    public BookingResponse handlePaymentSuccess(PaymentSuccessEvent event) {
        Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
        if (booking == null) {
            log.warn("[booking-service] PaymentSuccess ignored: bookingId={} not found", event.bookingId());
            return null;
        }
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            log.info("[booking-service] PaymentSuccess idempotent skip: bookingId={} already CONFIRMED pnr={}",
                    booking.getBookingId(), booking.getPnr());
            return toResponse(booking);
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            log.warn("[booking-service] PaymentSuccess ignored: bookingId={} is in status {}",
                    booking.getBookingId(), booking.getStatus());
            return toResponse(booking);
        }

        // 5-minute seat hold timeout check
        if (Instant.now().isAfter(booking.getExpiresAt())) {
            log.warn("[booking-service] Booking {} expired at {} before PaymentSuccess - releasing lock and marking EXPIRED",
                    booking.getBookingId(), booking.getExpiresAt());
            if (booking.getLockId() != null) {
                downstreamClient.releaseLock(booking.getLockId());
            }
            bookingRedisService.evictBookingSession(booking.getBookingId());
            return transitionToTerminalFailure(booking.getBookingId(),
                    BookingStatus.EXPIRED, "SEAT_HOLD_EXPIRED_BEFORE_PAYMENT", true);
        }

        // Confirm seat hold in inventory-service (outside DB transaction)
        SeatConfirmResponse confirmResponse;
        try {
            confirmResponse = downstreamClient.confirmLock(booking.getLockId(), booking.getBookingId());
        } catch (BookingStateException ex) {
            log.warn("[booking-service] Inventory lock expired/invalid during confirmation for bookingId={}: {}",
                    booking.getBookingId(), ex.getMessage());
            bookingRedisService.evictBookingSession(booking.getBookingId());
            return transitionToTerminalFailure(
                    booking.getBookingId(),
                    BookingStatus.EXPIRED,
                    "INVENTORY_LOCK_EXPIRED_DURING_CONFIRM",
                    true);
        }

        // Persist CONFIRMED + 10-digit PNR + Outbox BookingConfirmed atomically
        final SeatConfirmResponse finalConfirm = confirmResponse;
        BookingResponse confirmed = executeInNewTransaction(() -> {
            Booking fresh = findBookingEntityOrThrow(event.bookingId());
            if (fresh.getStatus() == BookingStatus.CONFIRMED) {
                return toResponse(fresh);
            }
            assertTransition(fresh, BookingStatus.CONFIRMED);

            BookingStatus previous = fresh.getStatus();
            String pnr = generateUniqueLuhnPnr();
            Instant confirmedAt = finalConfirm != null && finalConfirm.confirmedAt() != null
                    ? finalConfirm.confirmedAt()
                    : Instant.now();

            fresh.setStatus(BookingStatus.CONFIRMED);
            fresh.setPnr(pnr);
            fresh.setPaymentId(event.paymentId() != null ? event.paymentId() : fresh.getPaymentId());
            fresh.setPaymentStatus("SUCCESS");
            fresh.setTicketS3Key(buildTicketS3Key(fresh));

            List<String> allocatedSeats = new ArrayList<>();
            if (finalConfirm != null && finalConfirm.confirmedSeats() != null && !finalConfirm.confirmedSeats().isEmpty()) {
                for (int i = 0; i < fresh.getPassengers().size() && i < finalConfirm.confirmedSeats().size(); i++) {
                    SeatLockResponse.LockedSeatDto seat = finalConfirm.confirmedSeats().get(i);
                    String label = seat.coach() + "-" + seat.seatNo();
                    fresh.getPassengers().get(i).setSeatNo(label);
                    fresh.getPassengers().get(i).setPassengerStatus(PassengerBookingStatus.CNF);
                    allocatedSeats.add(label);
                }
            } else {
                fresh.getPassengers().forEach(p -> {
                    p.setPassengerStatus(PassengerBookingStatus.CNF);
                    if (p.getSeatNo() != null) {
                        allocatedSeats.add(p.getSeatNo());
                    }
                });
            }

            Booking saved = bookingRepository.save(fresh);
            recordStatusHistory(saved.getBookingId(), previous, BookingStatus.CONFIRMED,
                    "PAYMENT_SUCCESS:" + event.paymentId());

            BookingConfirmedEvent confirmedPayload = new BookingConfirmedEvent(
                    saved.getBookingId(),
                    saved.getUserId(),
                    saved.getPnr(),
                    saved.getTrainNo(),
                    saved.getJourneyDate(),
                    saved.getAmount(),
                    allocatedSeats,
                    confirmedAt
            );
            enqueueOutboxEvent(saved.getBookingId(), EVENT_BOOKING_CONFIRMED, confirmedPayload);

            log.info("[booking-service] Confirmed bookingId={} pnr={} seats={}",
                    saved.getBookingId(), saved.getPnr(), allocatedSeats);
            return toResponse(saved);
        });

        bookingRedisService.evictBookingSession(booking.getBookingId());
        return confirmed;
    }

    public BookingResponse handlePaymentFailed(PaymentFailedEvent event) {
        Booking booking = bookingRepository.findById(event.bookingId()).orElse(null);
        if (booking == null) {
            log.warn("[booking-service] PaymentFailed ignored: bookingId={} not found", event.bookingId());
            return null;
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            log.info("[booking-service] PaymentFailed skipped: bookingId={} already in status {}",
                    booking.getBookingId(), booking.getStatus());
            return toResponse(booking);
        }

        String lockId = booking.getLockId() != null ? booking.getLockId() : event.lockId();
        if (lockId != null && !lockId.isBlank()) {
            downstreamClient.releaseLock(lockId);
        }
        bookingRedisService.evictBookingSession(booking.getBookingId());

        String reason = event.failureReason() != null && !event.failureReason().isBlank()
                ? event.failureReason()
                : "PAYMENT_FAILED";
        return transitionToTerminalFailure(booking.getBookingId(), BookingStatus.PAYMENT_FAILED, reason, false);
    }

    // =========================================================================
    // Scheduled 5-Minute Hold Timeout Sweeper
    // =========================================================================

    @Scheduled(fixedDelayString = "${app.booking.expiry-sweep-ms:5000}")
    public void sweepExpiredBookings() {
        List<Booking> expired = bookingRepository.findByStatusAndExpiresAtBefore(
                BookingStatus.PENDING, Instant.now());
        if (expired.isEmpty()) {
            return;
        }

        for (Booking booking : expired) {
            try {
                if (booking.getLockId() != null) {
                    downstreamClient.releaseLock(booking.getLockId());
                }
                bookingRedisService.evictBookingSession(booking.getBookingId());
                transitionToTerminalFailure(
                        booking.getBookingId(), BookingStatus.EXPIRED, "SEAT_HOLD_TIMEOUT_EXPIRED", true);
            } catch (Exception ex) {
                log.warn("[booking-service] Failed to expire bookingId={}: {}",
                        booking.getBookingId(), ex.getMessage());
            }
        }
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void validateBookingRequest(CreateBookingRequest request) {
        if (request.fromStation().trim().equalsIgnoreCase(request.toStation().trim())) {
            throw new BusinessRuleException("fromStation and toStation must be different");
        }
        int paxCount = request.passengers().size();
        boolean isTatkal = request.quota() == QuotaType.TQ || request.quota() == QuotaType.PT;
        int maxAllowed = isTatkal
                ? bookingProperties.getMaxTatkalPassengersPerBooking()
                : bookingProperties.getMaxPassengersPerBooking();
        if (paxCount > maxAllowed) {
            throw new BusinessRuleException(
                    "Maximum " + maxAllowed + " passengers allowed per booking for quota " + request.quota());
        }
        if (paxCount != request.seats().size()) {
            throw new BusinessRuleException(
                    "Number of passengers (" + paxCount + ") must match number of selected seats (" + request.seats().size() + ")");
        }
        if (request.quota() == QuotaType.LD) {
            boolean hasFemale = request.passengers().stream().anyMatch(p -> p.gender() == Gender.FEMALE);
            if (!hasFemale) {
                throw new BusinessRuleException("Ladies quota (LD) requires at least one female passenger");
            }
        }
        if (request.quota() == QuotaType.SS) {
            boolean allEligible = request.passengers().stream().allMatch(p ->
                    (p.gender() == Gender.FEMALE && p.age() >= 58)
                            || (p.gender() != Gender.FEMALE && p.age() >= 60));
            if (!allEligible) {
                throw new BusinessRuleException(
                        "Senior Citizen quota (SS) requires age >= 60 (male/other) or >= 58 (female)");
            }
        }
    }

    private void validateTatkalValidProofs(
            CreateBookingRequest request,
            Map<String, PassengerResponse> verifiedPassengers) {
        if (request.quota() != QuotaType.TQ && request.quota() != QuotaType.PT) {
            return;
        }
        for (BookingPassengerDto pax : request.passengers()) {
            if (pax.passengerId() == null || pax.passengerId().isBlank()) {
                throw new BusinessRuleException(
                        "Tatkal quota (" + request.quota() + ") requires saved passengerId with verified government ID proof for " + pax.name());
            }
            PassengerResponse saved = verifiedPassengers.get(pax.passengerId());
            if (saved == null || saved.idType() == null
                    || saved.idNumberMasked() == null || saved.idNumberMasked().isBlank()) {
                throw new BusinessRuleException(
                        "Tatkal quota (" + request.quota() + ") requires a verified government ID proof in user-service for passenger " + pax.name());
            }
        }
    }

    private BookingResponse transitionToTerminalFailure(
            String bookingId, BookingStatus targetStatus, String reason, boolean emitSeatLockExpired) {
        return executeInNewTransaction(() -> {
            Booking fresh = findBookingEntityOrThrow(bookingId);
            if (fresh.getStatus() != BookingStatus.PENDING) {
                return toResponse(fresh);
            }
            assertTransition(fresh, targetStatus);

            BookingStatus previous = fresh.getStatus();
            fresh.setStatus(targetStatus);
            fresh.setPaymentStatus(targetStatus == BookingStatus.EXPIRED ? "EXPIRED" : "FAILED");
            fresh.getPassengers().forEach(p -> p.setPassengerStatus(PassengerBookingStatus.CANCELLED));
            Booking saved = bookingRepository.save(fresh);

            recordStatusHistory(saved.getBookingId(), previous, targetStatus, reason);
            enqueueBookingFailed(saved, reason);

            if (emitSeatLockExpired) {
                enqueueOutboxEvent(saved.getBookingId(), EVENT_SEAT_LOCK_EXPIRED, new SeatLockExpiredEvent(
                        saved.getBookingId(),
                        saved.getUserId(),
                        saved.getLockId(),
                        saved.getTrainNo(),
                        saved.getJourneyDate(),
                        Instant.now()
                ));
            }

            log.info("[booking-service] Transitioned bookingId={} {} -> {} reason={}",
                    saved.getBookingId(), previous, targetStatus, reason);
            return toResponse(saved);
        });
    }

    private String generateUniqueLuhnPnr() {
        for (int attempt = 0; attempt < 10; attempt++) {
            PnrSequence seq = pnrSequenceRepository.saveAndFlush(new PnrSequence());
            long nineDigitBase = PNR_BASE_OFFSET + seq.getSeqId();
            if (nineDigitBase > 999_999_999L) {
                nineDigitBase = 100_000_000L + (nineDigitBase % 900_000_000L);
            }
            String candidate = PnrLuhnUtil.fromNineDigitBase(nineDigitBase);
            if (!bookingRepository.existsByPnr(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate unique 10-digit Luhn PNR");
    }

    private String buildTicketS3Key(Booking booking) {
        return "etickets/" + booking.getJourneyDate() + "/" + booking.getPnr() + ".pdf";
    }

    private void assertTransition(Booking booking, BookingStatus target) {
        if (!booking.getStatus().canTransitionTo(target)) {
            throw new BookingStateException(
                    "Invalid booking state transition for " + booking.getBookingId()
                            + ": " + booking.getStatus() + " -> " + target);
        }
    }

    private void recordStatusHistory(
            String bookingId, BookingStatus fromStatus, BookingStatus toStatus, String reason) {
        statusHistoryRepository.save(BookingStatusHistory.builder()
                .bookingId(bookingId)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .reason(reason)
                .changedAt(Instant.now())
                .build());
    }

    private void enqueueBookingFailed(Booking booking, String reason) {
        BookingFailedEvent failedPayload = new BookingFailedEvent(
                booking.getBookingId(),
                booking.getUserId(),
                booking.getLockId(),
                booking.getTrainNo(),
                booking.getStatus(),
                reason,
                Instant.now()
        );
        enqueueOutboxEvent(booking.getBookingId(), EVENT_BOOKING_FAILED, failedPayload);
    }

    private void enqueueOutboxEvent(String aggregateId, String eventType, Object payloadObj) {
        try {
            String correlationId = MDC.get(CORRELATION_ID_KEY);
            if (correlationId == null || correlationId.isBlank()) {
                correlationId = UUID.randomUUID().toString();
            }
            JsonNode payloadNode = objectMapper.valueToTree(payloadObj);
            DomainEvent domainEvent = DomainEvent.of(
                    eventType, PRODUCER_NAME, correlationId, aggregateId, payloadNode);
            String serializedEnvelope = objectMapper.writeValueAsString(domainEvent);
            outboxEventRepository.save(OutboxEvent.builder()
                    .eventId(domainEvent.eventId())
                    .aggregateId(aggregateId)
                    .topic(bookingEventsTopic)
                    .eventType(eventType)
                    .correlationId(correlationId)
                    .payload(serializedEnvelope)
                    .createdAt(domainEvent.occuredAt())
                    .build());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event " + eventType, ex);
        }
    }

    private String computeRequestHash(CreateBookingRequest request) {
        try {
            return sha256Hex(objectMapper.writeValueAsBytes(request));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to compute idempotency request hash", ex);
        }
    }

    private String computeShortSignature(String input) {
        return sha256Hex(input.getBytes(StandardCharsets.UTF_8)).substring(0, 32);
    }

    private String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private <T> T executeInNewTransaction(java.util.function.Supplier<T> action) {
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return txTemplate.execute(status -> action.get());
    }

    private List<BookingPassengerDto> mapPassengers(Booking booking) {
        return booking.getPassengers().stream()
                .map(p -> new BookingPassengerDto(
                        p.getSavedPassengerId(),
                        p.getName(),
                        p.getAge(),
                        p.getGender(),
                        p.getBerthPreference(),
                        p.getSeatNo(),
                        p.getPassengerStatus()))
                .toList();
    }

    private BookingResponse toResponse(Booking booking) {
        return new BookingResponse(
                booking.getBookingId(),
                booking.getUserId(),
                booking.getTrainNo(),
                booking.getJourneyDate(),
                booking.getFromStation(),
                booking.getToStation(),
                booking.getClassCode(),
                booking.getQuota(),
                booking.getLockId(),
                booking.getStatus(),
                booking.getAmount(),
                booking.getPnr(),
                booking.getPaymentId(),
                booking.getPaymentGatewayUrl(),
                booking.getPaymentStatus(),
                booking.getExpiresAt(),
                booking.getCreatedAt(),
                mapPassengers(booking)
        );
    }
}
