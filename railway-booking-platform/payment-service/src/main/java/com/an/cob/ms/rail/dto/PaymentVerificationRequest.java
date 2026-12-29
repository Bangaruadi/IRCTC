package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.NotBlank;

public record PaymentVerificationRequest(

        @NotBlank(message = "orderId is required")
        String orderId,

        @NotBlank(message = "providerPaymentId is required")
        String providerPaymentId,

        @NotBlank(message = "signature is required")
        String signature,

        PaymentMethod paymentMethod

) {
}