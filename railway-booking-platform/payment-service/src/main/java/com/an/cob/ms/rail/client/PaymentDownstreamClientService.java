package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.BookingResponse;
import com.an.cob.ms.rail.dto.PassengerResponse;
import com.an.cob.ms.rail.dto.UserProfileResponse;
import com.an.cob.ms.rail.exception.BusinessRuleException;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.errors.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentDownstreamClientService {

    private final BookingClient bookingClient;
    private final UserClient userClient;

    @CircuitBreaker(name = "bookingServiceCB", fallbackMethod = "getBookingFallback")
    @Retry(name = "bookingServiceRetry")
    public BookingResponse fetchTrustedBooking(String bookingId) {
        try {
            BookingResponse booking = bookingClient.getBooking(bookingId);
            if (booking == null) {
                throw new ResourceNotFoundException("Booking not found: " + bookingId);
            }
            return booking;
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Booking not found: " + bookingId);
        }
    }

    @CircuitBreaker(name = "userServiceCB", fallbackMethod = "getUserProfileFallback")
    @Retry(name = "userServiceRetry")
    public Optional<UserProfileResponse> fetchUserContact(String userId) {
        try {
            // Also verify passenger directory is reachable as part of receipt enrichment
            List<PassengerResponse> passengers = userClient.listPassengers(userId);
            log.debug("[payment-service] Fetched {} saved passengers for receipt enrichment userId={}",
                    passengers != null ? passengers.size() : 0, userId);
            return Optional.ofNullable(userClient.getProfile(userId));
        } catch (Exception ex) {
            log.warn("[payment-service] Could not enrich contact details for userId={}: {}",
                    userId, ex.getMessage());
            return Optional.empty();
        }
    }

    @SuppressWarnings("unused")
    private BookingResponse getBookingFallback(String bookingId, Throwable ex) {
        if (ex instanceof ResourceNotFoundException rnfe) {
            throw rnfe;
        }
        log.error("[payment-service] booking-service unavailable while validating bookingId={}: {}",
                bookingId, ex.getMessage());
        throw new BusinessRuleException("Unable to verify booking details right now. Please retry shortly.");
    }

    @SuppressWarnings("unused")
    private Optional<UserProfileResponse> getUserProfileFallback(String userId, Throwable ex) {
        log.warn("[payment-service] user-service circuit fallback for userId={}: {}", userId, ex.getMessage());
        return Optional.empty();
    }
}