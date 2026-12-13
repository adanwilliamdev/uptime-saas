package com.uptime.dto;

public record TokenResponse(String accessToken, String tokenType, String refreshToken, long expiresIn) {

    public static TokenResponse bearer(String accessToken, String refreshToken, long expiresInSeconds) {
        return new TokenResponse(accessToken, "bearer", refreshToken, expiresInSeconds);
    }
}
