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
        @DefaultValue Login login) {

    public record Security(String secretKey, int accessTokenExpireMinutes,
                           @DefaultValue("uptime-saas") String issuer,
                           @DefaultValue("14") int refreshTokenExpireDays) {
    }

    public record Scheduler(boolean enabled, int tickSeconds) {
    }

    public record Notifications(int httpTimeoutSeconds, String mailFrom) {
    }

    /**
     * Limites por usuário (evita abuso de recursos em ambiente multiusuário).
     * {@code authRequestsPerMinute}: máximo de POSTs em /auth/login e /auth/register por IP por minuto (0 = sem limite).
     */
    public record Limits(@DefaultValue("50") int maxMonitorsPerUser,
                         @DefaultValue("20") int authRequestsPerMinute) {
    }

    /** Retenção do histórico de checagens ({@code ping_logs}). 0 desativa a limpeza. */
    public record Retention(@DefaultValue("90") int days) {
    }

    /** Proteção SSRF: por padrão, monitores/webhooks para redes internas são bloqueados. */
    public record Checks(@DefaultValue("false") boolean allowPrivateTargets) {
    }

    /** Proteção contra força bruta no login. */
    public record Login(@DefaultValue("5") int maxFailures, @DefaultValue("15") int lockMinutes) {
    }
}
