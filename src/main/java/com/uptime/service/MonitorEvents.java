package com.uptime.service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.springframework.stereotype.Component;

/**
 * Barramento de eventos em memória (substitui o Redis Pub/Sub): a interface se inscreve
 * e é atualizada em tempo real, via Vaadin Push, quando há checagens e incidentes.
 */
@Component
public class MonitorEvents {

    public enum Type { CHECK, INCIDENT_OPENED, INCIDENT_RESOLVED }

    public record Event(Type type, UUID userId, UUID monitorId, String monitorName, String cause) {
    }

    private final List<Consumer<Event>> listeners = new CopyOnWriteArrayList<>();

    /** Retorna um Runnable que cancela a inscrição. */
    public Runnable subscribe(Consumer<Event> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    public void publish(Event event) {
        for (Consumer<Event> listener : listeners) {
            try {
                listener.accept(event);
            } catch (RuntimeException ignored) {
                // um assinante com problema (ex.: sessão encerrada) não afeta os demais
            }
        }
    }
}
