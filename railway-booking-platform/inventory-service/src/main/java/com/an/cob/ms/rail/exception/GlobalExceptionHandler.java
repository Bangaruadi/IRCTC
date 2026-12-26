package com.an.cob.ms.rail.exception;

import com.an.cob.ms.rail.util.TracingHelper;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.OptimisticLockException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
@RequiredArgsConstructor
@Slf4j
public class GlobalExceptionHandler {

    private final TracingHelper tracingHelper;

    @ExceptionHandler({ResourceNotFoundException.class, EntityNotFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ProblemDetail handleNotFound(RuntimeException ex) {
        log.warn("[inventory-service] Resource not found: {}", ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler({ForbiddenAccessException.class, AccessDeniedException.class})
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ProblemDetail handleForbidden(RuntimeException ex) {
        log.warn("[inventory-service] Forbidden access: {}", ex.getMessage());
        return problem(HttpStatus.FORBIDDEN, "ERR_FORBIDDEN", ex.getMessage());
    }

    @ExceptionHandler({BusinessRuleException.class, IllegalArgumentException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ProblemDetail handleBusinessRule(RuntimeException ex) {
        log.warn("[inventory-service] Business rule violation: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "ERR_BUSINESS_RULE", ex.getMessage());
    }

    @ExceptionHandler(SeatAlreadyLockedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleSeatAlreadyLocked(SeatAlreadyLockedException ex) {
        log.warn("[inventory-service] Seat lock conflict: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "ERR_SEAT_LOCKED", ex.getMessage());
    }

    @ExceptionHandler(InsufficientInventoryException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleInsufficientInventory(InsufficientInventoryException ex) {
        log.warn("[inventory-service] Insufficient inventory: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "ERR_INSUFFICIENT_INVENTORY", ex.getMessage());
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleOptimisticLock(Exception ex) {
        log.warn("[inventory-service] Concurrent seat modification detected (optimistic lock): {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "ERR_CONCURRENT_BOOKING",
                "One or more selected seats were just locked or booked by another user. Please choose different seats");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleConflict(DataIntegrityViolationException ex) {
        log.error("[inventory-service] Data integrity violation", ex);
        return problem(HttpStatus.CONFLICT, "ERR_CONFLICT", "Request conflicts with existing data");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        String errors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("[inventory-service] Validation failed: {}", errors);
        return problem(HttpStatus.BAD_REQUEST, "ERR_VALIDATION_FAILED", errors);
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("[inventory-service] Unhandled exception", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "ERR_INTERNAL_ERROR", "Unexpected server error");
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