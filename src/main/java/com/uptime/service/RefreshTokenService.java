package com.uptime.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uptime.config.UptimeProperties;
import com.uptime.domain.RefreshToken;
import com.uptime.repository.RefreshTokenRepository;

/**
 * Refresh tokens opacos com rotação: cada uso revoga o token e emite outro. Só o hash SHA-256 fica no
 * banco. Se um token já revogado for reapresentado (indício de roubo), todos os tokens do usuário
 * são revogados. Os access tokens (JWT) continuam stateless e curtos; a revogação vale a partir do
 * próximo refresh.
 */
@Service
public class RefreshTokenService {

    public record Rotation(UUID userId, String refreshToken) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository tokens;
    private final Duration lifetime;

    public RefreshTokenService(RefreshTokenRepository tokens, UptimeProperties props) {
        this.tokens = tokens;
        this.lifetime = Duration.ofDays(Math.max(1, props.security().refreshTokenExpireDays()));
    }

    @Transactional
    public String issue(UUID userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new RefreshToken(userId, hash(raw), Instant.now().plus(lifetime)));
        return raw;
    }

    /** Valida o token, revoga-o e emite um novo. A revogação por reuso persiste mesmo com a exceção. */
    @Transactional(noRollbackFor = ApiException.class)
    public Rotation rotate(String raw) {
        Instant now = Instant.now();
        RefreshToken current = tokens.findByTokenHash(hash(raw))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token inválido"));
        if (current.isRevoked()) {
            tokens.revokeAllForUser(current.getUserId(), now); // reuso: derruba a família inteira
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token inválido");
        }
        if (current.isExpired(now)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token expirado");
        }
        if (tokens.revokeIfActive(current.getId(), now) == 0) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token inválido"); // corrida: outro pedido venceu
        }
        return new Rotation(current.getUserId(), issue(current.getUserId()));
    }

    /** Logout: revoga o token informado. Idempotente e sem revelar se o token existia. */
    @Transactional
    public void revoke(String raw) {
        tokens.findByTokenHash(hash(raw)).ifPresent(t -> tokens.revokeIfActive(t.getId(), Instant.now()));
    }

    @Scheduled(cron = "${uptime.retention.cron:0 45 3 * * *}")
    @Transactional
    public void purgeExpired() {
        tokens.deleteExpired(Instant.now().minus(Duration.ofDays(1)));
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
