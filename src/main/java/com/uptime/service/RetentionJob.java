package com.uptime.service;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.uptime.config.UptimeProperties;
import com.uptime.repository.PingLogRepository;

/** Remove logs de ping antigos diariamente, evitando crescimento ilimitado da tabela. */
@Component
@ConditionalOnProperty(name = "uptime.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class RetentionJob {

    private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);

    private final PingLogRepository pingLogs;
    private final int retentionDays;

    public RetentionJob(PingLogRepository pingLogs, UptimeProperties props) {
        this.pingLogs = pingLogs;
        this.retentionDays = props.retention().pingLogDays();
    }

    @Scheduled(cron = "${uptime.retention.cron:0 30 3 * * *}")
    @Transactional
    public void purge() {
        if (retentionDays <= 0) {
            return; // retenção desativada
        }
        try {
            int removed = pingLogs.deleteOlderThan(Instant.now().minus(Duration.ofDays(retentionDays)));
            log.info("Retenção: {} logs de ping com mais de {} dias removidos", removed, retentionDays);
        } catch (RuntimeException e) {
            log.error("Falha ao executar a retenção de logs", e);
        }
    }
}
