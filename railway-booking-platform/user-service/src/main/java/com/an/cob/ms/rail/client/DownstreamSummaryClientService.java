package com.an.cob.ms.rail.client;

import com.an.cob.ms.rail.dto.UserBookingHistorySummaryDto;
import com.an.cob.ms.rail.dto.UserPaymentSummaryDto;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class DownstreamSummaryClientService {

    private final BookingServiceClient bookingServiceClient;
    private final PaymentServiceClient paymentServiceClient;

    @CircuitBreaker(name = "bookingSummaryCB", fallbackMethod = "bookingSummaryFallback")
    @Retry(name = "bookingSummaryRetry")
    public UserBookingHistorySummaryDto fetchBookingSummary(String userId) {
        return bookingServiceClient.getUserBookingSummary(userId);
    }

    @CircuitBreaker(name = "paymentSummaryCB", fallbackMethod = "paymentSummaryFallback")
    @Retry(name = "paymentSummaryRetry")
    public UserPaymentSummaryDto fetchPaymentSummary(String userId) {
       return paymentServiceClient.getUserPaymentSummary(userId);
    }

    @SuppressWarnings("unused")
    private UserBookingHistorySummaryDto bookingSummaryFallback(String userId, Throwable ex) {
        log.warn("Fallback triggered for booking-service summary for userId={}: {}", userId, ex.getMessage());
        return UserBookingHistorySummaryDto.unavailable(userId);
    }

    @SuppressWarnings("unused")
    private UserPaymentSummaryDto paymentSummaryFallback(String userId, Throwable ex) {
        log.warn("Fallback triggered for payment-service summary for userId={}: {}", userId, ex.getMessage());
        return UserPaymentSummaryDto.unavailable(userId);
    }
}
