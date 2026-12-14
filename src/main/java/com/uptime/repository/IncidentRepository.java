package com.uptime.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.uptime.domain.Incident;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    Optional<Incident> findFirstByMonitorIdAndResolvedAtIsNullOrderByStartedAtDesc(UUID monitorId);

    List<Incident> findByMonitorIdOrderByStartedAtDesc(UUID monitorId, Pageable pageable);

    long countByResolvedAtIsNull();

    /** Incidentes em andamento ou iniciados desde {@code since}, dos monitores informados (mais recentes primeiro). */
    @Query("select i from Incident i where i.monitorId in :ids and (i.resolvedAt is null or i.startedAt >= :since) "
            + "order by i.startedAt desc")
    List<Incident> findOngoingOrSince(@Param("ids") List<UUID> ids, @Param("since") Instant since, Pageable pageable);

    @Modifying
    @Query("delete from Incident i where i.monitorId = :id")
    void deleteByMonitorId(@Param("id") UUID id);

    // ----------------------------------------------------- entrega/retry de notificações

    /** Alertas de abertura ainda não entregues (incidente segue aberto). */
    @Query("select i from Incident i where i.notified = false and i.resolvedAt is null "
            + "and i.startedAt >= :since and i.notifyAttempts < :maxAttempts")
    List<Incident> pendingOpened(@Param("since") Instant since, @Param("maxAttempts") int maxAttempts);

    /** Alertas de resolução ainda não entregues. */
    @Query("select i from Incident i where i.resolvedNotified = false and i.resolvedAt is not null "
            + "and i.resolvedAt >= :since and i.notifyAttempts < :maxAttempts")
    List<Incident> pendingResolved(@Param("since") Instant since, @Param("maxAttempts") int maxAttempts);

    /** Alerta de abertura de incidente já resolvido perdeu o sentido: descarta em vez de reenviar. */
    @Transactional
    @Modifying
    @Query("update Incident i set i.notified = true where i.notified = false and i.resolvedAt is not null")
    int skipStaleOpened();

    @Transactional
    @Modifying
    @Query("update Incident i set i.notified = true where i.id = :id")
    int markOpenedNotified(@Param("id") UUID id);

    @Transactional
    @Modifying
    @Query("update Incident i set i.resolvedNotified = true where i.id = :id")
    int markResolvedNotified(@Param("id") UUID id);

    @Transactional
    @Modifying
    @Query("update Incident i set i.notifyAttempts = i.notifyAttempts + 1, i.lastNotifyAttemptAt = :now "
            + "where i.id = :id")
    int registerAttempt(@Param("id") UUID id, @Param("now") Instant now);

    /**
     * Reivindica atomicamente uma nova tentativa (só uma instância vence). Retorna 1 se reivindicou,
     * 0 se outra instância já tentou depois de {@code notBefore}.
     */
    @Transactional
    @Modifying
    @Query("update Incident i set i.notifyAttempts = i.notifyAttempts + 1, i.lastNotifyAttemptAt = :now "
            + "where i.id = :id and (i.lastNotifyAttemptAt is null or i.lastNotifyAttemptAt < :notBefore)")
    int claimAttempt(@Param("id") UUID id, @Param("now") Instant now, @Param("notBefore") Instant notBefore);
}
