package com.an.cob.ms.rail.exception;

import com.an.cob.ms.rail.util.TracingHelper;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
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
@Slf4j
public class GlobalExceptionHandler {

    private final TracingHelper tracingHelper;

    @ExceptionHandler({ResourceNotFoundException.class, EntityNotFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ProblemDetail handleNotFound(RuntimeException ex) {
        log.warn("[payment-service] Resource not found: {}", ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler({ForbiddenAccessException.class, AccessDeniedException.class})
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ProblemDetail handleForbidden(RuntimeException ex) {
        log.warn("[payment-service] Forbidden access: {}", ex.getMessage());
        return problem(HttpStatus.FORBIDDEN, "ERR_FORBIDDEN", ex.getMessage());
    }

    @ExceptionHandler(InvalidWebhookSignatureException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ProblemDetail handleInvalidSignature(InvalidWebhookSignatureException ex) {
        log.warn("[payment-service] Invalid webhook/checkout signature: {}", ex.getMessage());
        return problem(HttpStatus.UNAUTHORIZED, "ERR_INVALID_SIGNATURE", ex.getMessage());
    }

    @ExceptionHandler({BusinessRuleException.class, IllegalArgumentException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ProblemDetail handleBusinessRule(RuntimeException ex) {
        log.warn("[payment-service] Business rule violation: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "ERR_BUSINESS_RULE", ex.getMessage());
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException ex) {
        log.warn("[payment-service] Missing required header: {}", ex.getHeaderName());
        return problem(HttpStatus.BAD_REQUEST, "ERR_MISSING_HEADER",
                "Required request header '" + ex.getHeaderName() + "' is missing");
    }

    @ExceptionHandler(PaymentStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handlePaymentState(PaymentStateException ex) {
        log.warn("[payment-service] Invalid payment state transition: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "ERR_INVALID_PAYMENT_STATE", ex.getMessage());
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handleRateLimit(RateLimitExceededException ex) {
        log.warn("[payment-service] Rate limit exceeded: {}", ex.getMessage());
        ProblemDetail detail = problem(HttpStatus.TOO_MANY_REQUESTS, "ERR_RATE_LIMIT_EXCEEDED", ex.getMessage());
        detail.setProperty("retryAfterSeconds", ex.getRetryAfterSeconds());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(detail);
    }

    @ExceptionHandler(AllGatewayUnavailableException.class)
    public ResponseEntity<ProblemDetail> handleAllGatewaysUnavailable(AllGatewayUnavailableException ex) {
        log.error("[payment-service] All payment gateways unavailable: {}", ex.getMessage());
        ProblemDetail detail = problem(HttpStatus.SERVICE_UNAVAILABLE, "ERR_GATEWAYS_UNAVAILABLE", ex.getMessage());
        detail.setProperty("retryAfterSeconds", ex.getRetryAfterSeconds());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
                .body(detail);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleOptimisticLock(Exception ex) {
        log.warn("[payment-service] Concurrent payment modification detected: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, "ERR_CONCURRENT_MODIFICATION",
                "Payment was concurrently updated. Please refresh and retry.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleConflict(DataIntegrityViolationException ex) {
        log.error("[payment-service] Data integrity violation", ex);
        return problem(HttpStatus.CONFLICT, "ERR_CONFLICT", "Request conflicts with existing payment record");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        String errors = ex.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("[payment-service] Validation failed: {}", errors);
        return problem(HttpStatus.BAD_REQUEST, "ERR_VALIDATION_FAILED", errors);
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("[payment-service] Unhandled exception", ex);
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