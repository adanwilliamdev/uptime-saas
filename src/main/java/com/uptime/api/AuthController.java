package com.uptime.api;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.uptime.dto.LoginRequest;
import com.uptime.domain.AppUser;
import com.uptime.dto.RefreshRequest;
import com.uptime.dto.RegisterRequest;
import com.uptime.dto.TokenResponse;
import com.uptime.dto.UserResponse;
import com.uptime.service.RefreshTokenService;
import com.uptime.service.TokenService;
import com.uptime.service.UserService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final UserService users;
    private final TokenService tokens;
    private final RefreshTokenService refreshTokens;

    public AuthController(UserService users, TokenService tokens, RefreshTokenService refreshTokens) {
        this.users = users;
        this.tokens = tokens;
        this.refreshTokens = refreshTokens;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.from(users.register(request.email(), request.password()));
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        AppUser user = users.authenticate(request.email(), request.password());
        return tokenPair(user.getId(), refreshTokens.issue(user.getId()));
    }

    /** Troca um refresh token válido por um novo par de tokens (o refresh token usado é revogado). */
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        RefreshTokenService.Rotation rotation = refreshTokens.rotate(request.refreshToken());
        users.requireById(rotation.userId()); // conta removida: não renova
        return tokenPair(rotation.userId(), rotation.refreshToken());
    }

    /** Revoga o refresh token informado (idempotente). */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        refreshTokens.revoke(request.refreshToken());
    }

    private TokenResponse tokenPair(UUID userId, String refreshToken) {
        return TokenResponse.bearer(tokens.createAccessToken(userId), refreshToken, tokens.accessTokenSeconds());
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return UserResponse.from(users.requireById(CurrentUser.id(jwt)));
    }
}
