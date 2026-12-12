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

    /** Linhas [createdAt, up, responseTimeMs] em ordem cronológica, para agregação em buckets. */
    @Query("select p.createdAt, p.up, p.responseTimeMs from PingLog p "
            + "where p.monitorId = :id and p.createdAt >= :since order by p.createdAt asc")
    List<Object[]> series(@Param("id") UUID id, @Param("since") Instant since);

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
