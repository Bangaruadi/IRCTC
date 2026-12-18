package com.an.cob.ms.rail.dto;

public record TokenResponse(String accessToken, String refreshToken, long expiresInSeconds, String tokenType) {
}
