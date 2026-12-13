package com.uptime.service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.springframework.stereotype.Component;

/**
 * Barramento de eventos: a interface se inscreve e é atualizada em tempo real, via Vaadin Push,
 * quando há checagens e incidentes. Os assinantes locais recebem o evento na hora; se houver um
 * {@link PgEventRelay}, o evento também é difundido às outras instâncias via PostgreSQL LISTEN/NOTIFY.
 */
@Component
public class MonitorEvents {

    public enum Type { CHECK, INCIDENT_OPENED, INCIDENT_RESOLVED }

    public record Event(Type type, UUID userId, UUID monitorId, String monitorName, String cause) {
    }

    private final List<Consumer<Event>> listeners = new CopyOnWriteArrayList<>();
    private volatile Consumer<Event> remoteBroadcaster;

    /** Retorna um Runnable que cancela a inscrição. */
    public Runnable subscribe(Consumer<Event> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    /** Publica para os assinantes desta instância e difunde para as demais. */
    public void publish(Event event) {
        dispatchLocal(event);
        Consumer<Event> relay = remoteBroadcaster;
        if (relay != null) {
            relay.accept(event);
        }
    }

    /** Chamado pelo relay ao receber, de outra instância, um evento já difundido. */
    void receiveRemote(Event event) {
        dispatchLocal(event);
    }

    void setRemoteBroadcaster(Consumer<Event> broadcaster) {
        this.remoteBroadcaster = broadcaster;
    }

    private void dispatchLocal(Event event) {
        for (Consumer<Event> listener : listeners) {
            try {
                listener.accept(event);
            } catch (RuntimeException ignored) {
                // um assinante com problema (ex.: sessão encerrada) não afeta os demais
            }
        }
    }
}
