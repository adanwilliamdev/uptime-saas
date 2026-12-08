package com.uptime.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    @Modifying
    @Query("delete from PingLog p where p.monitorId = :id")
    void deleteByMonitorId(@Param("id") UUID id);

    @Modifying
    @Query("delete from PingLog p where p.createdAt < :before")
    int deleteOlderThan(@Param("before") Instant before);
}
