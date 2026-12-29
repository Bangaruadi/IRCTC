package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.NotBlank;

public record SimulatorCheckoutRequest(
        @NotBlank(message = "orderId is required")
        String orderId,
        @NotBlank(message = "token is required")
        String token,
        PaymentMethod paymentMethod,
        String cardNumber,
        String upiId,
        String bankCode,
        String otp,
        String forceOutcome
) {}