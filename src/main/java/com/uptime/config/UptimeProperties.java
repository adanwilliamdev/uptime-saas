package com.uptime.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "uptime")
public record UptimeProperties(
        Security security,
        Scheduler scheduler,
        Notifications notifications,
        @DefaultValue Limits limits,
        @DefaultValue Retention retention,
        @DefaultValue Checks checks,
        @DefaultValue Login login,
        @DefaultValue Metrics metrics,
        @DefaultValue RateLimit rateLimit) {

    /** Chave JWT (HS256), validade dos tokens e claims {@code iss}/{@code aud} exigidas na API. */
    public record Security(String secretKey, int accessTokenExpireMinutes,
                           @DefaultValue("30") int refreshTokenExpireDays,
                           @DefaultValue("uptime-saas") String issuer,
                           @DefaultValue("uptime-saas-api") String audience) {
    }

    public record Scheduler(boolean enabled, int tickSeconds) {
    }

    public record Notifications(int httpTimeoutSeconds, String mailFrom) {
    }

    /** Limites por usuário (evita abuso de recursos em ambiente multiusuário). */
    public record Limits(@DefaultValue("50") int maxMonitorsPerUser) {
    }

    /** Retenção do histórico de checagens ({@code ping_logs}). 0 desativa a limpeza. */
    public record Retention(@DefaultValue("90") int days) {
    }

    /** Proteção SSRF: por padrão, monitores/webhooks para redes internas são bloqueados. */
    public record Checks(@DefaultValue("false") boolean allowPrivateTargets) {
    }

    /** Proteção contra força bruta no login (por e-mail). */
    public record Login(@DefaultValue("5") int maxFailures, @DefaultValue("15") int lockMinutes) {
    }

    /** Credenciais HTTP Basic de {@code /metrics}. Sem senha, o endpoint fica bloqueado. */
    public record Metrics(@DefaultValue("prometheus") String username, @DefaultValue("") String password) {
    }

    /** Limites por endereço IP na API de autenticação (0 desativa o respectivo limite). */
    public record RateLimit(@DefaultValue("5") int registerMax,
                            @DefaultValue("60") int registerWindowMinutes,
                            @DefaultValue("20") int loginFailuresMax,
                            @DefaultValue("15") int loginFailuresWindowMinutes) {
    }
}
