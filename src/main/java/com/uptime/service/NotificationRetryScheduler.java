package com.uptime.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Reenvia, a cada minuto, alertas de incidente que falharam. */
@Component
@ConditionalOnProperty(name = "uptime.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationRetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(NotificationRetryScheduler.class);

    private final IncidentNotifier notifier;

    public NotificationRetryScheduler(IncidentNotifier notifier) {
        this.notifier = notifier;
    }

    @Scheduled(fixedDelayString = "PT60S", initialDelayString = "PT30S")
    public void retry() {
        try {
            notifier.retryPending();
        } catch (RuntimeException e) {
            log.error("Erro ao reenviar notificações pendentes", e);
        }
    }
}
