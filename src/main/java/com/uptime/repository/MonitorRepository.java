package com.uptime.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.uptime.domain.Monitor;

public interface MonitorRepository extends JpaRepository<Monitor, UUID> {

    List<Monitor> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Monitor> findByIdAndUserId(UUID id, UUID userId);

    List<Monitor> findByActiveTrue();

    long countByUserId(UUID userId);

    long countByActiveFalse();

    long countByActiveTrueAndLastStatusTrue();

    long countByActiveTrueAndLastStatusFalse();
}
