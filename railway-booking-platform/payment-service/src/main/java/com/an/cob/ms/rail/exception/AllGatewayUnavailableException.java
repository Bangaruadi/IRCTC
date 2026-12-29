package com.an.cob.ms.rail.exception;

import lombok.Getter;

@Getter
public class AllGatewayUnavailableException extends RuntimeException {
	private final long retryAfterSeconds;
    public AllGatewayUnavailableException(String message,long retryAfterSeconds) {
        super(message);
		this.retryAfterSeconds = retryAfterSeconds;
    }
}