package com.uptime.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uptime.domain.Incident;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    Optional<Incident> findFirstByMonitorIdAndResolvedAtIsNullOrderByStartedAtDesc(UUID monitorId);

    List<Incident> findByMonitorIdOrderByStartedAtDesc(UUID monitorId, Pageable pageable);

    long countByResolvedAtIsNull();

    @Modifying
    @Query("delete from Incident i where i.monitorId = :id")
    void deleteByMonitorId(@Param("id") UUID id);
}
