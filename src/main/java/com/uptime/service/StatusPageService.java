package com.uptime.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uptime.domain.AppUser;
import com.uptime.domain.Incident;
import com.uptime.domain.Monitor;
import com.uptime.dto.PublicStatusResponse;
import com.uptime.dto.StatusPageRequest;
import com.uptime.dto.StatusPageResponse;
import com.uptime.repository.IncidentRepository;
import com.uptime.repository.MonitorRepository;
import com.uptime.repository.PingLogRepository;
import com.uptime.repository.UserRepository;

/**
 * Página de status pública (opt-in). O dono escolhe o endereço e quais monitores aparecem; a visão
 * pública expõe apenas nome, estado, uptime e duração dos incidentes.
 */
@Service
public class StatusPageService {

    static final int UPTIME_WINDOW_DAYS = 30;
    static final int INCIDENT_WINDOW_DAYS = 14;
    static final int MAX_INCIDENTS = 20;

    // Mesma regra de StatusPageRequest: o serviço também valida porque a interface Vaadin o chama direto.
    private static final Pattern SLUG = Pattern.compile("^[a-z0-9][a-z0-9-]{1,62}[a-z0-9]$");

    private final UserRepository users;
    private final MonitorRepository monitors;
    private final PingLogRepository pingLogs;
    private final IncidentRepository incidents;

    public StatusPageService(UserRepository users, MonitorRepository monitors, PingLogRepository pingLogs,
                             IncidentRepository incidents) {
        this.users = users;
        this.monitors = monitors;
        this.pingLogs = pingLogs;
        this.incidents = incidents;
    }

    private AppUser requireUser(UUID userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Usuário não encontrado"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String pathOf(String slug) {
        return "/status/" + slug;
    }

    @Transactional(readOnly = true)
    public StatusPageResponse get(UUID userId) {
        AppUser user = requireUser(userId);
        if (user.getStatusSlug() == null) {
            return StatusPageResponse.disabled();
        }
        List<UUID> ids = monitors.findByUserIdAndPublicVisibleTrueOrderByNameAsc(userId).stream()
                .map(Monitor::getId).toList();
        return new StatusPageResponse(true, user.getStatusSlug(), user.getStatusTitle(),
                pathOf(user.getStatusSlug()), ids);
    }

    /** Ativa ou atualiza a página: define endereço, título e a lista completa de monitores exibidos. */
    @Transactional
    public StatusPageResponse configure(UUID userId, StatusPageRequest r) {
        AppUser user = requireUser(userId);
        String slug = r.slug() == null ? "" : r.slug().trim().toLowerCase(Locale.ROOT);
        if (!SLUG.matcher(slug).matches()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Endereço: 3 a 64 caracteres, só letras, números e hífen (sem hífen nas pontas)");
        }
        List<Monitor> mine = monitors.findByUserIdOrderByCreatedAtDesc(userId);
        Set<UUID> owned = new HashSet<>();
        mine.forEach(m -> owned.add(m.getId()));
        Set<UUID> wanted = new HashSet<>(r.monitorIds() == null ? List.of() : r.monitorIds());
        if (!owned.containsAll(wanted)) {
            // mesma resposta para "não existe" e "é de outra conta": não revela IDs alheios
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Monitor não encontrado");
        }
        if (users.existsByStatusSlugAndIdNot(slug, userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "Este endereço já está em uso");
        }

        user.setStatusSlug(slug);
        user.setStatusTitle(blankToNull(r.title()));
        try {
            users.saveAndFlush(user); // a unicidade é garantida pelo índice; pega a corrida entre duas contas
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "Este endereço já está em uso");
        }
        for (Monitor m : mine) {
            m.setPublicVisible(wanted.contains(m.getId()));
        }
        return new StatusPageResponse(true, slug, user.getStatusTitle(), pathOf(slug),
                mine.stream().filter(Monitor::isPublicVisible).map(Monitor::getId).toList());
    }

    /** Desativa a página (o endereço fica livre) e torna todos os monitores privados de novo. */
    @Transactional
    public void disable(UUID userId) {
        AppUser user = requireUser(userId);
        user.setStatusSlug(null);
        user.setStatusTitle(null);
        monitors.findByUserIdOrderByCreatedAtDesc(userId).forEach(m -> m.setPublicVisible(false));
    }

    /** Visão pública por endereço. 404 tanto para endereço inexistente quanto desativado. */
    @Transactional(readOnly = true)
    public PublicStatusResponse publicStatus(String slug) {
        String key = slug == null ? "" : slug.trim().toLowerCase(Locale.ROOT);
        AppUser user = users.findByStatusSlug(key)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Página não encontrada"));
        List<Monitor> shown = monitors.findByUserIdAndPublicVisibleTrueOrderByNameAsc(user.getId());
        Instant now = Instant.now();

        Map<UUID, double[]> stats = new HashMap<>(); // id -> {total, up, avgLatency}
        List<Incident> recent = List.of();
        if (!shown.isEmpty()) {
            List<UUID> ids = shown.stream().map(Monitor::getId).toList();
            for (Object[] row : pingLogs.summarize(ids, now.minus(Duration.ofDays(UPTIME_WINDOW_DAYS)))) {
                double total = ((Number) row[1]).doubleValue();
                double up = row[2] == null ? 0 : ((Number) row[2]).doubleValue();
                double avg = row[3] == null ? 0 : ((Number) row[3]).doubleValue();
                stats.put((UUID) row[0], new double[] {total, up, avg});
            }
            recent = incidents.findOngoingOrSince(ids, now.minus(Duration.ofDays(INCIDENT_WINDOW_DAYS)),
                    PageRequest.of(0, MAX_INCIDENTS));
        }

        List<PublicStatusResponse.Component> components = new ArrayList<>();
        Map<UUID, String> names = new HashMap<>();
        for (Monitor m : shown) {
            names.put(m.getId(), m.getName());
            double[] s = stats.get(m.getId());
            Double pct = s == null || s[0] == 0 ? null : round(s[1] / s[0] * 100.0, 2);
            Double avg = s == null || s[1] == 0 ? null : round(s[2], 0);
            components.add(new PublicStatusResponse.Component(m.getName(), m.status(), pct, avg));
        }

        List<PublicStatusResponse.Incident> publicIncidents = new ArrayList<>();
        for (Incident i : recent) {
            Instant end = i.getResolvedAt() != null ? i.getResolvedAt() : now;
            publicIncidents.add(new PublicStatusResponse.Incident(names.get(i.getMonitorId()), i.getStartedAt(),
                    i.getResolvedAt(), Math.max(0, Duration.between(i.getStartedAt(), end).getSeconds())));
        }

        String title = user.getStatusTitle() != null ? user.getStatusTitle() : "Status dos serviços";
        String overall = StatusSummary.overall(components.stream().map(PublicStatusResponse.Component::status).toList());
        return new PublicStatusResponse(title, overall, now, UPTIME_WINDOW_DAYS, components, publicIncidents);
    }

    private static double round(double v, int places) {
        double f = Math.pow(10, places);
        return Math.round(v * f) / f;
    }
}
