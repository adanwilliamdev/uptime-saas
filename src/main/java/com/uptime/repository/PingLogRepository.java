package com.uptime.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.uptime.domain.PingLog;

public interface PingLogRepository extends JpaRepository<PingLog, Long> {

    List<PingLog> findByMonitorIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
            UUID monitorId, Instant since, Pageable pageable);

    long countByMonitorIdAndCreatedAtGreaterThanEqual(UUID monitorId, Instant since);

    long countByMonitorIdAndCreatedAtGreaterThanEqualAndUpTrue(UUID monitorId, Instant since);

    @Query("select avg(p.responseTimeMs) from PingLog p "
            + "where p.monitorId = :id and p.createdAt >= :since and p.up = true")
    Double averageLatencyOfSuccessful(@Param("id") UUID id, @Param("since") Instant since);

    /**
     * Histórico agregado no banco (PostgreSQL {@code date_bin}). Linhas
     * [início do bucket, total, sucessos, latência média dos sucessos, p95 dos sucessos].
     * O p95 usa {@code percentile_disc} (nearest-rank: ceil(n*0.95)-ésimo valor).
     */
    @Query(value = "select date_bin(:bucketMinutes * interval '1 minute', created_at, cast(:since as timestamptz)) as bucket_start, "
            + "count(*) as total, "
            + "count(*) filter (where is_up) as up_count, "
            + "coalesce(avg(response_time_ms) filter (where is_up), 0) as avg_ms, "
            + "coalesce(percentile_disc(0.95) within group (order by response_time_ms) filter (where is_up), 0) as p95_ms "
            + "from ping_logs where monitor_id = :id and created_at >= :since "
            + "group by 1 order by 1", nativeQuery = true)
    List<Object[]> historyBuckets(@Param("id") UUID id, @Param("since") Instant since,
                                  @Param("bucketMinutes") int bucketMinutes);

    /** Linhas [monitorId, total, sucessos, latência média dos sucessos] agrupadas por monitor. */
    @Query("select p.monitorId, count(p), sum(case when p.up = true then 1 else 0 end), "
            + "avg(case when p.up = true then p.responseTimeMs end) "
            + "from PingLog p where p.monitorId in :ids and p.createdAt >= :since group by p.monitorId")
    List<Object[]> summarize(@Param("ids") List<UUID> ids, @Param("since") Instant since);

    @Transactional
    @Modifying
    @Query("delete from PingLog p where p.createdAt < :before")
    int deleteOlderThan(@Param("before") Instant before);

    /** Apaga até {@code batchSize} linhas antigas por transação (evita lock longo e bloat). */
    @Transactional
    @Modifying
    @Query(value = "delete from ping_logs where id in "
            + "(select id from ping_logs where created_at < :before order by id limit :batchSize)",
            nativeQuery = true)
    int deleteBatchOlderThan(@Param("before") Instant before, @Param("batchSize") int batchSize);

    @Modifying
    @Query("delete from PingLog p where p.monitorId = :id")
    void deleteByMonitorId(@Param("id") UUID id);
}
