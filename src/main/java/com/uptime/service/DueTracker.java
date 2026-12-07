package com.uptime.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.uptime.domain.Monitor;

/**
 * Decide quais monitores venceram o próprio {@code intervalSeconds}, permitindo
 * múltiplos intervalos de monitoramento (ex.: um a cada 30s, outro a cada 5 min).
 */
public class DueTracker {

    private final Map<UUID, Long> lastRunNanos = new ConcurrentHashMap<>();

    /** Retorna os monitores devidos em {@code nowNanos} e marca-os como executados agora. */
    public List<Monitor> due(List<Monitor> activeMonitors, long nowNanos) {
        List<Monitor> due = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (Monitor monitor : activeMonitors) {
            seen.add(monitor.getId());
            Long last = lastRunNanos.get(monitor.getId());
            if (last == null || nowNanos - last >= monitor.getIntervalSeconds() * 1_000_000_000L) {
                due.add(monitor);
                lastRunNanos.put(monitor.getId(), nowNanos);
            }
        }
        // evita crescimento indefinido quando monitores são removidos/pausados
        lastRunNanos.keySet().retainAll(seen);
        return due;
    }

    /** Libera o monitor para ser tentado de novo no próximo tick. */
    public void release(UUID monitorId) {
        lastRunNanos.remove(monitorId);
    }
}
