package com.uptime.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.uptime.dto.StatusPageRequest;
import com.uptime.dto.StatusPageResponse;
import com.uptime.service.StatusPageService;

import jakarta.validation.Valid;

/** Configuração (autenticada) da página de status pública do usuário. */
@RestController
@RequestMapping("/api/v1/status-page")
public class StatusPageController {

    private final StatusPageService service;

    public StatusPageController(StatusPageService service) {
        this.service = service;
    }

    @GetMapping
    public StatusPageResponse get(@AuthenticationPrincipal Jwt jwt) {
        return service.get(CurrentUser.id(jwt));
    }

    @PutMapping
    public StatusPageResponse configure(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StatusPageRequest request) {
        return service.configure(CurrentUser.id(jwt), request);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@AuthenticationPrincipal Jwt jwt) {
        service.disable(CurrentUser.id(jwt));
    }
}
