package com.uptime.service;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.uptime.domain.Monitor;
import com.uptime.repository.MonitorRepository;

import jakarta.annotation.PreDestroy;

/** Em cada "tick" curto, dispara (em threads virtuais) as checagens dos monitores vencidos. */
@Component
@ConditionalOnProperty(name = "uptime.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class MonitorScheduler {

    private static final Logger log = LoggerFactory.getLogger(MonitorScheduler.class);

    private final MonitorRepository monitors;
    private final MonitorCheckRunner runner;
    private final DueTracker tracker = new DueTracker();
    private final Set<UUID> running = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public MonitorScheduler(MonitorRepository monitors, MonitorCheckRunner runner) {
        this.monitors = monitors;
        this.runner = runner;
    }

    @Scheduled(fixedDelayString = "PT${uptime.scheduler.tick-seconds:5}S", initialDelayString = "PT5S")
    public void tick() {
        try {
            for (Monitor monitor : tracker.due(monitors.findByActiveTrue(), System.nanoTime())) {
                UUID id = monitor.getId();
                if (!running.add(id)) {
                    continue; // checagem anterior ainda em andamento
                }
                try {
                    executor.submit(() -> {
                        try {
                            runner.run(id);
                        } catch (RuntimeException e) {
                            log.error("Falha na checagem do monitor {}", id, e);
                        } finally {
                            running.remove(id);
                        }
                    });
                } catch (RuntimeException e) {
                    running.remove(id);
                    tracker.release(id);
                    log.error("Falha ao agendar checagem do monitor {}", id, e);
                }
            }
        } catch (RuntimeException e) {
            log.error("Erro no loop do scheduler", e); // o scheduler nunca deve morrer por erro pontual
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
