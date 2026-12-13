package com.uptime.service;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.uptime.config.UptimeProperties;
import com.uptime.repository.PingLogRepository;

/** Remove checagens antigas para a tabela {@code ping_logs} não crescer indefinidamente. */
@Component
public class PingLogRetention {

    private static final Logger log = LoggerFactory.getLogger(PingLogRetention.class);

    private static final int BATCH_SIZE = 5_000;

    private final PingLogRepository pingLogs;
    private final UptimeProperties props;

    public PingLogRetention(PingLogRepository pingLogs, UptimeProperties props) {
        this.pingLogs = pingLogs;
        this.props = props;
    }

    @Scheduled(cron = "${uptime.retention.cron:0 17 3 * * *}")
    public void purge() {
        int days = props.retention().days();
        if (days <= 0) {
            return;
        }
        Instant before = Instant.now().minus(Duration.ofDays(days));
        long removed = 0;
        int batch;
        do {
            batch = pingLogs.deleteBatchOlderThan(before, BATCH_SIZE); // uma transação por lote
            removed += batch;
        } while (batch == BATCH_SIZE && !Thread.currentThread().isInterrupted());
        if (removed > 0) {
            log.info("Retenção: {} checagens com mais de {} dias removidas", removed, days);
        }
    }
}
