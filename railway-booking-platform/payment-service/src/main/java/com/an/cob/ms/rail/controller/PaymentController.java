package com.an.cob.ms.rail.controller;

import com.an.cob.ms.rail.security.SecurityAuthorizationHelper;
import com.an.cob.ms.rail.service.ConvenienceFeeService;
import com.an.cob.ms.rail.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.an.cob.ms.rail.dto.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final ConvenienceFeeService convenienceFeeService;
    private final SecurityAuthorizationHelper securityHelper;

    @PostMapping("/initiate")
    public ResponseEntity<PaymentResponse> initiatePayment(
            @Valid @RequestBody InitiatePaymentRequest request,
            Authentication authentication
    ) {
        String userId = securityHelper.extractAuthenticatedUserId(authentication);
        boolean isAdminOrService = securityHelper.isAdminOrService(authentication);

        PaymentResponse response = paymentService.initiatePayment(
                request,
                userId,
                isAdminOrService
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @PostMapping("/verify")
    public ResponseEntity<PaymentResponse> verifyPayment(
            @Valid @RequestBody PaymentVerificationRequest request,
            Authentication authentication
    ) {
        String userId = securityHelper.extractAuthenticatedUserId(authentication);

        return ResponseEntity.ok(
                paymentService.verifyClientPayment(request, userId)
        );
    }

    @GetMapping("/methods")
    public ResponseEntity<List<PaymentMethodOptionDto>> getPaymentMethods() {
        return ResponseEntity.ok(
                convenienceFeeService.listAvailableMethods()
        );
    }

    @GetMapping("/{paymentId}")
    public ResponseEntity<PaymentResponse> getPayment(
            @PathVariable("paymentId") String paymentId,
            Authentication authentication
    ) {
        PaymentResponse response = paymentService.getPayment(paymentId);

        securityHelper.assertOwnerOrAdmin(
                response.userId(),
                authentication
        );

        return ResponseEntity.ok(response);
    }

    @GetMapping("/booking/{bookingId}")
    public ResponseEntity<PaymentResponse> getPaymentByBooking(
            @PathVariable("bookingId") String bookingId,
            Authentication authentication
    ) {
        PaymentResponse response = paymentService.getPaymentByBooking(bookingId);

        securityHelper.assertOwnerOrAdmin(
                response.userId(),
                authentication
        );

        return ResponseEntity.ok(response);
    }

    @GetMapping("/booking/{bookingId}/status")
    public ResponseEntity<PaymentResponse> getPaymentStatusByBooking(
            @PathVariable("bookingId") String bookingId,
            Authentication authentication
    ) {
        PaymentResponse response = paymentService.getPaymentByBooking(bookingId);

        securityHelper.assertOwnerOrAdmin(
                response.userId(),
                authentication
        );

        return ResponseEntity.ok(response);
    }

    @PostMapping("/{paymentId}/refund")
    public ResponseEntity<RefundResponse> initiateRefund(
            @PathVariable("paymentId") String paymentId,
            @Valid @RequestBody(required = false) RefundRequest request,
            Authentication authentication
    ) {
        PaymentResponse payment = paymentService.getPayment(paymentId);

        securityHelper.assertOwnerOrAdmin(
                payment.userId(),
                authentication
        );

        String actor = securityHelper.extractAuthenticatedUserId(authentication);

        return ResponseEntity.ok(
                paymentService.initiateRefund(
                        paymentId,
                        request,
                        actor
                )
        );
    }

    @GetMapping("/{paymentId}/refund-status")
    public ResponseEntity<List<RefundResponse>> getRefundStatus(
            @PathVariable("paymentId") String paymentId,
            Authentication authentication
    ) {
        PaymentResponse payment = paymentService.getPayment(paymentId);

        securityHelper.assertOwnerOrAdmin(
                payment.userId(),
                authentication
        );

        return ResponseEntity.ok(
                paymentService.getRefundStatus(paymentId)
        );
    }

    @GetMapping("/user/{userId}/history")
    public ResponseEntity<PageResponse<PaymentResponse>> getUserPaymentHistory(
            @PathVariable("userId") String userId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            Authentication authentication
    ) {
        securityHelper.assertOwnerOrAdmin(
                userId,
                authentication
        );

        return ResponseEntity.ok(
                paymentService.getUserPaymentHistory(
                        userId,
                        page,
                        size
                )
        );
    }

    @GetMapping("/internal/user/{userId}/summary")
    public ResponseEntity<UserPaymentSummaryDto> getUserPaymentSummary(
            @PathVariable("userId") String userId,
            Authentication authentication
    ) {
        securityHelper.assertOwnerOrAdmin(
                userId,
                authentication
        );

        return ResponseEntity.ok(
                paymentService.getUserPaymentSummary(userId)
        );
    }

    /**
     * Public Razorpay webhook listener authenticated by
     * HMAC-SHA256 X-Razorpay-Signature over raw body.
     */
    @PostMapping("/webhook/razorpay")
    public ResponseEntity<PaymentResponse> handleRazorpayWebhook(
            @RequestHeader(
                    value = "X-Razorpay-Signature",
                    required = false
            ) String signature,
            @RequestBody String rawPayload
    ) {
        return ResponseEntity.ok(
                paymentService.processWebhook(
                        PaymentProvider.RAZORPAY,
                        rawPayload,
                        signature
                )
        );
    }

    /**
     * Public PayU webhook listener authenticated by
     * HMAC-SHA256 X-PayU-Signature over raw body.
     */
    @PostMapping("/webhook/payu")
    public ResponseEntity<PaymentResponse> handlePayUWebhook(
            @RequestHeader(
                    value = "X-PayU-Signature",
                    required = false
            ) String signature,
            @RequestBody String rawPayload
    ) {
        return ResponseEntity.ok(
                paymentService.processWebhook(
                        PaymentProvider.PAYU,
                        rawPayload,
                        signature
                )
        );
    }
}