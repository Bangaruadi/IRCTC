package com.an.cob.ms.rail.exception;

import lombok.Getter;

@Getter
public class PaymentServiceUnavailableException extends RuntimeException {
    private final String bookingId;
    private final String retryUrl;

    public PaymentServiceUnavailableException(String message, String bookingId, String retryUrl) {
        super(message);
        this.bookingId = bookingId;
        this.retryUrl = retryUrl;
    }
}