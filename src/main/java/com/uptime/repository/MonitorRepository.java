package com.uptime.repository;

import java.time.Instant;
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

    /** Monitores exibidos na página de status pública do usuário. */
    List<Monitor> findByUserIdAndPublicVisibleTrueOrderByNameAsc(UUID userId);

    List<Monitor> findByActiveTrue();

    /**
     * Seleciona monitores vencidos travando as linhas ({@code FOR UPDATE SKIP LOCKED}): instâncias
     * concorrentes recebem conjuntos disjuntos. Deve rodar dentro de uma transação.
     */
    @Query(value = "select * from monitors where is_active = true "
            + "and (next_check_at is null or next_check_at <= :now) "
            + "order by next_check_at asc nulls first limit :limit for update skip locked",
            nativeQuery = true)
    List<Monitor> claimDue(@Param("now") Instant now, @Param("limit") int limit);

    long countByUserId(UUID userId);

    @Query("select m.id from Monitor m where m.userId = :userId")
    List<UUID> findIdsByUserId(@Param("userId") UUID userId);

    long countByActiveFalse();

    long countByActiveTrueAndLastStatusTrue();

    long countByActiveTrueAndLastStatusFalse();
}
