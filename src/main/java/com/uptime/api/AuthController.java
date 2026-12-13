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

import com.uptime.domain.AppUser;
import com.uptime.dto.LoginRequest;
import com.uptime.dto.RefreshRequest;
import com.uptime.dto.RegisterRequest;
import com.uptime.dto.TokenResponse;
import com.uptime.dto.UserResponse;
import com.uptime.service.ApiException;
import com.uptime.service.AuthRateLimiter;
import com.uptime.service.RefreshTokenService;
import com.uptime.service.TokenService;
import com.uptime.service.UserService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final UserService users;
    private final TokenService tokens;
    private final RefreshTokenService refreshTokens;
    private final AuthRateLimiter rateLimiter;

    public AuthController(UserService users, TokenService tokens, RefreshTokenService refreshTokens,
                          AuthRateLimiter rateLimiter) {
        this.users = users;
        this.tokens = tokens;
        this.refreshTokens = refreshTokens;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        rateLimiter.checkRegister(http.getRemoteAddr());
        return UserResponse.from(users.register(request.email(), request.password()));
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        String ip = http.getRemoteAddr();
        rateLimiter.checkLogin(ip);
        AppUser user;
        try {
            user = users.authenticate(request.email(), request.password());
        } catch (ApiException e) {
            if (e.getStatus() == HttpStatus.UNAUTHORIZED) {
                rateLimiter.recordLoginFailure(ip);
            }
            throw e;
        }
        return tokenResponse(user.getId(), refreshTokens.issue(user.getId()));
    }

    /** Troca um refresh token válido por um novo par de tokens (o refresh token antigo é invalidado). */
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        RefreshTokenService.Issued next = refreshTokens.rotate(request.refreshToken());
        return tokenResponse(next.userId(), next.token());
    }

    /** Encerra a sessão revogando o refresh token informado. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        refreshTokens.revoke(request.refreshToken());
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return UserResponse.from(users.requireById(CurrentUser.id(jwt)));
    }

    private TokenResponse tokenResponse(UUID userId, String refreshToken) {
        return TokenResponse.bearer(tokens.createAccessToken(userId), refreshToken, tokens.accessTokenTtlSeconds());
    }
}
