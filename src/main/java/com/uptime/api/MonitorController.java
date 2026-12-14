package com.uptime.api;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.uptime.dto.IncidentResponse;
import com.uptime.dto.MonitorHistory;
import com.uptime.dto.MonitorRequest;
import com.uptime.dto.MonitorResponse;
import com.uptime.dto.MonitorUpdateRequest;
import com.uptime.dto.PingLogResponse;
import com.uptime.dto.UptimeResponse;
import com.uptime.service.ApiException;
import com.uptime.service.MonitorService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/monitors")
public class MonitorController {

    private final MonitorService service;

    public MonitorController(MonitorService service) {
        this.service = service;
    }

    private static int range(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    name + " deve estar entre " + min + " e " + max);
        }
        return value;
    }

    @GetMapping
    public List<MonitorResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(CurrentUser.id(jwt));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MonitorResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MonitorRequest request) {
        return service.create(CurrentUser.id(jwt), request);
    }

    @PatchMapping("/{id}")
    public MonitorResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                  @Valid @RequestBody MonitorUpdateRequest request) {
        return service.update(CurrentUser.id(jwt), id, request);
    }

    /** Agenda uma checagem imediata (executada pelo agendador em alguns segundos). */
    @PostMapping("/{id}/check")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MonitorResponse checkNow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.checkNow(CurrentUser.id(jwt), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        service.delete(CurrentUser.id(jwt), id);
    }

    @GetMapping("/{id}/logs")
    public List<PingLogResponse> logs(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                      @RequestParam(defaultValue = "24") int hours,
                                      @RequestParam(defaultValue = "500") int limit) {
        return service.logs(CurrentUser.id(jwt), id, range("hours", hours, 1, 24 * 30), range("limit", limit, 1, 5000));
    }

    @GetMapping("/{id}/uptime")
    public UptimeResponse uptime(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                 @RequestParam(defaultValue = "7") int days) {
        return service.uptime(CurrentUser.id(jwt), id, range("days", days, 1, 365));
    }

    @GetMapping("/{id}/history")
    public MonitorHistory history(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                  @RequestParam(defaultValue = "24") int hours,
                                  @RequestParam(name = "bucket_minutes", defaultValue = "60") int bucketMinutes) {
        return service.history(CurrentUser.id(jwt), id, range("hours", hours, 1, 24 * 30),
                range("bucket_minutes", bucketMinutes, 1, 1440));
    }

    @GetMapping("/{id}/incidents")
    public List<IncidentResponse> incidents(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                            @RequestParam(defaultValue = "50") int limit) {
        return service.incidents(CurrentUser.id(jwt), id, range("limit", limit, 1, 500));
    }
}
