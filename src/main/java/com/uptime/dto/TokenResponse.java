package com.uptime.dto;

/** Resposta de login/refresh. {@code expiresIn} é a validade do access token, em segundos. */
public record TokenResponse(String accessToken, String tokenType, String refreshToken, long expiresIn) {

    public static TokenResponse bearer(String accessToken, String refreshToken, long expiresIn) {
        return new TokenResponse(accessToken, "bearer", refreshToken, expiresIn);
    }
}
