package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;

public record PaymentMethodOptionDto(

        PaymentMethod method,

        String displayName,

        String feeDescription,

        BigDecimal percentageFee,

        BigDecimal flatFee,

        BigDecimal gstPercentage,

        boolean instantRefund,

        String refundSettlementEta

) {
}