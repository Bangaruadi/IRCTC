package com.an.cob.ms.rail.dto;

import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

public record RefundRequest(

        @DecimalMin(
                value = "0.01",
                message = "Refund amount must be positive"
        )
        BigDecimal amount,

        String reason

) {
}