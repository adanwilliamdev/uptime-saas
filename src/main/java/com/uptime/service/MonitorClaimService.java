package com.uptime.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uptime.domain.Monitor;
import com.uptime.repository.MonitorRepository;

/**
 * "Reivindica" monitores vencidos de forma atômica: seleciona com {@code FOR UPDATE SKIP LOCKED} e
 * avança {@code next_check_at} na mesma transação. Com várias instâncias, cada monitor é checado
 * por uma só. O avanço funciona como lease: {@code max(intervalo, timeout + folga)}, para que uma
 * checagem lenta não seja disparada de novo enquanto ainda roda.
 */
@Service
public class MonitorClaimService {

    private static final int LEASE_SLACK_SECONDS = 5;

    private final MonitorRepository monitors;

    public MonitorClaimService(MonitorRepository monitors) {
        this.monitors = monitors;
    }

    @Transactional
    public List<UUID> claimDue(int limit) {
        return claimDue(Instant.now(), limit);
    }

    @Transactional
    public List<UUID> claimDue(Instant now, int limit) {
        List<Monitor> due = monitors.claimDue(now, limit);
        for (Monitor m : due) {
            long leaseSeconds = Math.max(m.getIntervalSeconds(), m.getTimeoutSeconds() + LEASE_SLACK_SECONDS);
            m.setNextCheckAt(now.plusSeconds(leaseSeconds));
        }
        return due.stream().map(Monitor::getId).toList();
    }
}
