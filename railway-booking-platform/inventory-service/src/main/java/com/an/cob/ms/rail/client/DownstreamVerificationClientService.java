package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.BookingStatusDto;
import com.an.cob.ms.rail.dto.PassengerResponse;
import com.an.cob.ms.rail.exception.BusinessRuleException;
import com.an.cob.ms.rail.exception.ForbiddenAccessException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DownstreamVerificationClientService {

    private static final Set<String> CONFIRMABLE_BOOKING_STATUSES = Set.of(
            "INITIATED", "PAYMENT_PENDING", "PAID", "CONFIRMED", "LOCKED"
    );

    private final UserClient userClient;
    private final BookingClient bookingClient;

    /**
     * Verifies that all submitted passengerIds belong to {@code userId} in user-service (IDOR protection).
     */
    @CircuitBreaker(name = "userServiceCB", fallbackMethod = "verifyPassengersFallback")
    @Retry(name = "userServiceRetry")
    public void verifyPassengersBelongToUser(String userId, List<String> passengerIds) {
        if (passengerIds == null || passengerIds.isEmpty()) {
            return;
        }

        List<PassengerResponse> userPassengers = userClient.listPassengers(userId);
        Set<String> validIds = userPassengers == null
                ? Set.of()
                : userPassengers.stream().map(PassengerResponse::passengerId).collect(Collectors.toSet());

        for (String passengerId : passengerIds) {
            if (!validIds.contains(passengerId)) {
                throw new ForbiddenAccessException(
                        "Passenger ID " + passengerId + " does not belong to user " + userId + "."
                );
            }
        }
    }

    /**
     * Verifies booking state directly from booking-service before finalizing seat confirmation.
     */
    @CircuitBreaker(name = "bookingServiceCB", fallbackMethod = "verifyBookingFallback")
    @Retry(name = "bookingServiceRetry")
    public BookingStatusDto verifyBookingForConfirmation(String bookingId) {
        BookingStatusDto status = bookingClient.getBookingStatus(bookingId);
        if (status == null || status.status() == null) {
            throw new BusinessRuleException("Booking " + bookingId + " not found in booking-service");
        }
        if ("CANCELLED".equalsIgnoreCase(status.status()) || "FAILED".equalsIgnoreCase(status.status())) {
            throw new BusinessRuleException(
                    "Cannot confirm seats for booking " + bookingId + " with status " + status.status()
            );
        }
        if (!CONFIRMABLE_BOOKING_STATUSES.contains(status.status().toUpperCase())) {
            log.warn("[inventory-service] Proceeding with unexpected booking status={} for bookingId={}",
                    status.status(), bookingId);
        }
        return status;
    }

    @SuppressWarnings("unused")
    private void verifyPassengersFallback(String userId, List<String> passengerIds, Throwable ex) {
        if (ex instanceof ForbiddenAccessException fae) {
            throw fae;
        }
        log.error("[inventory-service] user-service verification unavailable for userId={}: {}", userId, ex.getMessage());
        throw new BusinessRuleException("Unable to verify passenger ownership with user-service. Please retry shortly.");
    }

    @SuppressWarnings("unused")
    private BookingStatusDto verifyBookingFallback(String bookingId, Throwable ex) {
        if (ex instanceof BusinessRuleException bre) {
            throw bre;
        }
        log.warn("[inventory-service] booking-service verification fallback triggered for bookingId={}: {}",
                bookingId, ex.getMessage());
        throw new BusinessRuleException("Unable to verify booking status with booking-service. Please retry shortly.");
    }
}
