package com.an.cob.ms.rail.exception;

import com.an.cob.ms.rail.util.TracingHelper;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.OptimisticLockException;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.kafka.common.errors.ResourceNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
@RequiredArgsConstructor
@Log4j2
public class GlobalExceptionHandler {

    private final TracingHelper tracingHelper;

    @ExceptionHandler({ResourceNotFoundException.class, EntityNotFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ProblemDetail handleNotFound(RuntimeException ex) {
        log.warn("[booking-service] Resource not found: {}", ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler({ForbiddenAccessException.class, AccessDeniedException.class})
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ProblemDetail handleForbidden(RuntimeException ex) {
        log.warn("[booking-service] Forbidden access: {}", ex.getMessage());
        return problem(HttpStatus.FORBIDDEN, "ERR_FORBIDDEN", ex.getMessage());
    }

    @ExceptionHandler({BusinessRuleException.class, IllegalArgumentException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ProblemDetail handleBusinessRule(RuntimeException ex) {
        log.warn("[booking-service] Business rule violation: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "ERR_BUSINESS_RULE", ex.getMessage());
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException ex) {
        log.warn("[booking-service] Missing required header: {}", ex.getHeaderName());
        return problem(HttpStatus.BAD_REQUEST, "ERR_MISSING_HEADER",
                "Required request header '" + ex.getHeaderName() + "' is missing");
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleIdempotencyConflict(IdempotencyConflictException ex) {
        log.warn("[booking-service] Idempotency conflict: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "ERR_IDEMPOTENCY_CONFLICT", ex.getMessage());
    }

    @ExceptionHandler(BookingStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleBookingState(BookingStateException ex) {
        log.warn("[booking-service] Invalid booking state transition: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "ERR_INVALID_BOOKING_STATE", ex.getMessage());
    }

    @ExceptionHandler(PaymentServiceUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ProblemDetail handlePaymentServiceUnavailable(PaymentServiceUnavailableException ex) {
        log.error("[booking-service] Payment service unavailable for bookingId={}: {}",
                ex.getBookingId(), ex.getMessage());
        ProblemDetail detail = problem(
                HttpStatus.SERVICE_UNAVAILABLE, "ERR_PAYMENT_SERVICE_UNAVAILABLE", ex.getMessage());
        detail.setProperty("bookingId", ex.getBookingId());
        detail.setProperty("retryUrl", ex.getRetryUrl());
        return detail;
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleOptimisticLock(Exception ex) {
        log.warn("[booking-service] Concurrent booking modification detected: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "ERR_CONCURRENT_MODIFICATION",
                "Booking was concurrently updated. Please refresh and retry.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleConflict(DataIntegrityViolationException ex) {
        log.error("[booking-service] Data integrity violation", ex);
        return problem(HttpStatus.CONFLICT, "ERR_CONFLICT", "Request conflicts with existing booking data");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        String errors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("[booking-service] Validation failed: {}", errors);
        return problem(HttpStatus.BAD_REQUEST, "ERR_VALIDATION_FAILED", errors);
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("[booking-service] Unhandled exception", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "ERR_INTERNAL_SERVER_ERROR", "Unexpected server error");
    }

    private ProblemDetail problem(HttpStatus status, String code, String message) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setProperty("timestamp", Instant.now().toString());
        detail.setProperty("errorCode", code);
        Map<String, Object> traceProps = new HashMap<>();
        traceProps.put("traceId", tracingHelper.getCurrentTraceId());
        traceProps.put("spanId", tracingHelper.getCurrentSpanId());
        detail.setProperties(traceProps);
        return detail;
    }
}