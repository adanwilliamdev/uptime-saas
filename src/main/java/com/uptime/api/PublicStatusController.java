package com.uptime.api;

import java.util.concurrent.TimeUnit;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.uptime.dto.PublicStatusResponse;
import com.uptime.service.ApiException;
import com.uptime.service.StatusPageHtml;
import com.uptime.service.StatusPageService;

/** Página de status pública: sem autenticação, somente leitura. */
@RestController
public class PublicStatusController {

    private static final CacheControl CACHE = CacheControl.maxAge(30, TimeUnit.SECONDS).cachePublic();

    private final StatusPageService service;

    public PublicStatusController(StatusPageService service) {
        this.service = service;
    }

    @GetMapping(value = "/api/v1/public/status/{slug}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PublicStatusResponse> json(@PathVariable String slug) {
        return ResponseEntity.ok().cacheControl(CACHE).body(service.publicStatus(slug));
    }

    @GetMapping(value = "/status/{slug}", produces = "text/html;charset=UTF-8")
    public ResponseEntity<String> page(@PathVariable String slug) {
        try {
            return ResponseEntity.ok().cacheControl(CACHE)
                    .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'")
                    .header("Referrer-Policy", "no-referrer")
                    .body(StatusPageHtml.render(service.publicStatus(slug)));
        } catch (ApiException e) {
            // HTML próprio: o handler de erros da API responde JSON, incompatível com text/html
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(StatusPageHtml.notFound());
        }
    }
}
