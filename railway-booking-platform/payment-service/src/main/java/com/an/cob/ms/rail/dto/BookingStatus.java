package com.an.cob.ms.rail.dto;

public enum BookingStatus {
    PENDING,
    CONFIRMED,
    ABORTED,
    PAYMENT_FAILED,
    EXPIRED;

    public boolean canTransitionTo(BookingStatus target) {
        if (this == PENDING) {
            return target == CONFIRMED
                    || target == ABORTED
                    || target == PAYMENT_FAILED
                    || target == EXPIRED;
        }
        return false;
    }
}