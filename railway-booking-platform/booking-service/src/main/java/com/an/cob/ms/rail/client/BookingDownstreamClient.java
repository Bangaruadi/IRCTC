package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.exception.BookingStateException;
import com.an.cob.ms.rail.exception.BusinessRuleException;
import com.an.cob.ms.rail.exception.ForbiddenAccessException;
import com.an.cob.ms.rail.exception.PaymentServiceUnavailableException;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingDownstreamClient {

    private final UserClient userClient;
    private final InventoryClient inventoryClient;
    private final PaymentClient paymentClient;

    /**
     * Verifies that all passengerIds referenced in the booking belong to the authenticated user in user-service.
     */
    @CircuitBreaker(name = "userServiceCB", fallbackMethod = "verifyPassengersFallback")
    @Retry(name = "userServiceRetry")
    public Map<String, PassengerResponse> verifyAndFetchUserPassengers(String userId, List<String> passengerIds) {
        if (passengerIds == null || passengerIds.isEmpty()) {
            return Map.of();
        }
        List<PassengerResponse> savedPassengers = userClient.listPassengers(userId);
        Set<String> validIds = savedPassengers == null
                ? Set.of()
                : savedPassengers.stream()
                        .map(PassengerResponse::passengerId)
                        .collect(Collectors.toSet());

        for (String passengerId : passengerIds) {
            if (!validIds.contains(passengerId)) {
                throw new ForbiddenAccessException(
                        "Passenger ID " + passengerId + " does not exist in user " + userId + "'s directory");
            }
        }

        return savedPassengers.stream()
                .filter(p -> passengerIds.contains(p.passengerId()))
                .collect(Collectors.toMap(
                        PassengerResponse::passengerId,
                        p -> p,
                        (first, second) -> first));
    }

    /**
     * Acquires a 5-minute atomic seat hold in inventory-service.
     */
    @CircuitBreaker(name = "inventoryServiceCB", fallbackMethod = "lockSeatsFallback")
    @Retry(name = "inventoryServiceRetry")
    public SeatLockResponse lockSeats(SeatLockRequest request) {
        try {
            return inventoryClient.lockSeats(request);
        } catch (FeignException.Conflict ex) {
            throw new BookingStateException("One or more selected seats are already locked or booked by another user");
        } catch (FeignException.BadRequest ex) {
            throw new BusinessRuleException(
                    "Invalid seat lock request for train " + request.trainNo() + ": " + ex.contentUTF8());
        } catch (FeignException.Forbidden ex) {
            throw new ForbiddenAccessException("Inventory service denied seat lock request");
        }
    }

    /**
     * Releases an active seat hold in inventory-service.
     */
    @CircuitBreaker(name = "inventoryServiceCB", fallbackMethod = "releaseLockFallback")
    @Retry(name = "inventoryServiceRetry")
    public void releaseLock(String lockId) {
        if (lockId == null || lockId.isBlank()) {
            return;
        }
        inventoryClient.releaseLock(lockId);
    }

    /**
     * Confirms a HELD seat lock into BOOKED in inventory-service.
     */
    @CircuitBreaker(name = "inventoryServiceCB", fallbackMethod = "confirmLockFallback")
    @Retry(name = "inventoryServiceRetry")
    public SeatConfirmResponse confirmLock(String lockId, String bookingId) {
        try {
            return inventoryClient.confirmLock(lockId, new SeatConfirmRequest(bookingId));
        } catch (FeignException.Conflict | FeignException.NotFound ex) {
            throw new BookingStateException(
                    "Seat lock " + lockId + " expired or could not be confirmed for booking " + bookingId);
        } catch (FeignException.BadRequest ex) {
            throw new BusinessRuleException(
                    "Inventory rejected confirmation for booking " + bookingId + ": " + ex.contentUTF8());
        }
    }

    /**
     * Initiates a payment order synchronously in payment-service.
     */
    @CircuitBreaker(name = "paymentServiceCB", fallbackMethod = "initiatePaymentFallback")
    @Retry(name = "paymentServiceRetry")
    public PaymentInitiateResponse initiatePayment(PaymentInitiateRequest request) {
        try {
            return paymentClient.initiatePayment(request);
        } catch (FeignException ex) {
            log.error("[booking-service] payment-service initiatePayment failed for bookingId={}: {}",
                    request.bookingId(), ex.getMessage());
            throw new PaymentServiceUnavailableException(
                    "Payment service is temporarily unavailable. Your seats are held for 5 minutes; please retry payment.",
                    request.bookingId(),
                    "/api/v1/bookings/" + request.bookingId() + "/payment-status");
        }
    }

    @SuppressWarnings("unused")
    private Map<String, PassengerResponse> verifyPassengersFallback(
            String userId, List<String> passengerIds, Throwable ex) {
        if (ex instanceof ForbiddenAccessException fae) {
            throw fae;
        }
        log.error("[booking-service] user-service passenger verification unavailable for userId={}: {}",
                userId, ex.getMessage());
        throw new BusinessRuleException("Unable to verify passenger directory with user-service. Please retry shortly.");
    }

    @SuppressWarnings("unused")
    private PaymentInitiateResponse initiatePaymentFallback(PaymentInitiateRequest request, Throwable ex) {
        log.error("[booking-service] paymentInitiateCB fallback triggered for bookingId={}: {}",
                request.bookingId(), ex.getMessage());
        throw new PaymentServiceUnavailableException(
                "Payment service is temporarily unavailable. Your seats are held for 5 minutes; please retry payment.",
                request.bookingId(),
                "/api/v1/bookings/" + request.bookingId() + "/payment-status");
    }

    @SuppressWarnings("unused")
    private SeatLockResponse lockSeatsFallback(SeatLockRequest request, Throwable ex) {
        if (ex instanceof BookingStateException bse) {
            throw bse;
        }
        if (ex instanceof BusinessRuleException bre) {
            throw bre;
        }
        if (ex instanceof ForbiddenAccessException fae) {
            throw fae;
        }
        log.error("[booking-service] inventory-service lockSeats fallback triggered for bookingId={}: {}",
                request.bookingId(), ex.getMessage());
        throw new BusinessRuleException("Seat locking service is temporarily unavailable. Please retry shortly.");
    }

    @SuppressWarnings("unused")
    private void releaseLockFallback(String lockId, Throwable ex) {
        log.warn("[booking-service] inventory-service releaseLock fallback for lockId={} (Redis/DB TTL will auto-expire): {}",
                lockId, ex.getMessage());
    }

    @SuppressWarnings("unused")
    private SeatConfirmResponse confirmLockFallback(String lockId, String bookingId, Throwable ex) {
        if (ex instanceof BookingStateException bse) {
            throw bse;
        }
        if (ex instanceof BusinessRuleException bre) {
            throw bre;
        }
        log.error("[booking-service] inventory-service confirmLock fallback for lockId={} bookingId={}: {}",
                lockId, bookingId, ex.getMessage());
        throw new IllegalStateException("Inventory service temporarily unavailable during seat confirmation", ex);
    }
}