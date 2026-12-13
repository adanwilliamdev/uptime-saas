package com.uptime.service;

import java.time.Clock;
import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.uptime.config.UptimeProperties;

/**
 * Limites por endereço IP na autenticação: cadastros (cada tentativa conta) e falhas de login.
 * Complementa o bloqueio por e-mail do {@link LoginAttemptService}, que não impede um único IP de
 * testar muitos e-mails. Em memória, por instância.
 */
@Component
public class AuthRateLimiter {

    private final RateLimiter register;
    private final RateLimiter loginFailures;

    public AuthRateLimiter(UptimeProperties props) {
        UptimeProperties.RateLimit rl = props.rateLimit();
        Clock clock = Clock.systemUTC();
        this.register = new RateLimiter(rl.registerMax(), Duration.ofMinutes(rl.registerWindowMinutes()), clock);
        this.loginFailures = new RateLimiter(rl.loginFailuresMax(),
                Duration.ofMinutes(rl.loginFailuresWindowMinutes()), clock);
    }

    /** Conta uma tentativa de cadastro; lança 429 se o IP excedeu a cota. */
    public void checkRegister(String ip) {
        if (!register.tryAcquire(key(ip))) {
            throw tooMany();
        }
    }

    /** Lança 429 se o IP acumulou falhas de login demais. */
    public void checkLogin(String ip) {
        if (loginFailures.isLimited(key(ip))) {
            throw tooMany();
        }
    }

    public void recordLoginFailure(String ip) {
        loginFailures.hit(key(ip));
    }

    private static String key(String ip) {
        return ip == null || ip.isBlank() ? "unknown" : ip;
    }

    private static ApiException tooMany() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                "Muitas tentativas a partir deste endereço. Tente novamente mais tarde.");
    }
}
