package com.uptime.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uptime.config.UptimeProperties;
import com.uptime.domain.RefreshToken;
import com.uptime.repository.RefreshTokenRepository;

/**
 * Refresh tokens opacos (256 bits aleatórios), guardados apenas como hash e rotacionados a cada uso.
 * Se um token já usado/revogado for apresentado de novo, assume-se vazamento e todas as sessões
 * do usuário são revogadas.
 */
@Service
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    /** Resultado de uma rotação: o usuário dono do token e o novo refresh token em claro. */
    public record Issued(UUID userId, String token) {
    }

    private final RefreshTokenRepository tokens;
    private final UptimeProperties props;

    public RefreshTokenService(RefreshTokenRepository tokens, UptimeProperties props) {
        this.tokens = tokens;
        this.props = props;
    }

    /** Cria um novo refresh token para o usuário e devolve o valor em claro (só aparece aqui). */
    @Transactional
    public String issue(UUID userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = Instant.now().plus(props.security().refreshTokenExpireDays(), ChronoUnit.DAYS);
        tokens.save(new RefreshToken(userId, hash(raw), expiresAt));
        return raw;
    }

    /**
     * Consome o token e emite um novo. {@code noRollbackFor}: a revogação em massa por reuso
     * precisa ser confirmada mesmo com a exceção 401.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public Issued rotate(String raw) {
        RefreshToken current = raw == null ? null : tokens.findByTokenHash(hash(raw)).orElse(null);
        if (current == null) {
            throw invalid();
        }
        Instant now = Instant.now();
        if (current.getRevokedAt() != null) {
            tokens.revokeAllForUser(current.getUserId(), now); // reuso de token já consumido
            throw invalid();
        }
        if (current.getExpiresAt().isBefore(now)) {
            throw invalid();
        }
        if (tokens.revokeIfActive(current.getId(), now) == 0) {
            tokens.revokeAllForUser(current.getUserId(), now); // uso concorrente do mesmo token
            throw invalid();
        }
        return new Issued(current.getUserId(), issue(current.getUserId()));
    }

    /** Logout: revoga o token informado (idempotente; tokens desconhecidos são ignorados). */
    @Transactional
    public void revoke(String raw) {
        if (raw == null) {
            return;
        }
        tokens.findByTokenHash(hash(raw)).ifPresent(t -> tokens.revokeIfActive(t.getId(), Instant.now()));
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token inválido ou expirado");
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
