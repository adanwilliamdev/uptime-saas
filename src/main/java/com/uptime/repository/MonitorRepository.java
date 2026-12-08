package com.uptime.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.uptime.domain.Monitor;

public interface MonitorRepository extends JpaRepository<Monitor, UUID> {

    List<Monitor> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Monitor> findByIdAndUserId(UUID id, UUID userId);

    List<Monitor> findByActiveTrue();

    long countByUserId(UUID userId);

    @Query("select m.id from Monitor m where m.userId = :userId")
    List<UUID> findIdsByUserId(@Param("userId") UUID userId);

    long countByActiveFalse();

    long countByActiveTrueAndLastStatusTrue();

    long countByActiveTrueAndLastStatusFalse();
}
