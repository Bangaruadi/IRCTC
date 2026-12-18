package com.an.cob.ms.rail.dto;

public record SendOtpResponse(String message, long expiresInSeconds, String otp) {
}
