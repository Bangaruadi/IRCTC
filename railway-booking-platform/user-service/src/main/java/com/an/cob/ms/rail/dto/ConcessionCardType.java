package com.an.cob.ms.rail.dto;

import java.math.BigDecimal;

public enum ConcessionCardType {
    SENIOR_CITIZEN(new BigDecimal("40.00")),
    ARMED_FORCES(new BigDecimal("50.00")),
    DIVYANG(new BigDecimal("75.00")),
    STUDENT(new BigDecimal("25.00"));

    private final BigDecimal defaultDiscountPercentage;

    ConcessionCardType(BigDecimal defaultDiscountPercentage) {
        this.defaultDiscountPercentage = defaultDiscountPercentage;
    }

    public BigDecimal getDefaultDiscountPercentage() {
        return defaultDiscountPercentage;
    }
}