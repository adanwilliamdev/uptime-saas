package com.uptime.service;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.uptime.config.UptimeProperties;

/**
 * Proteção contra SSRF: impede que monitores e webhooks apontem para a rede interna
 * (localhost, redes privadas, link-local/metadata de nuvem). Pode ser desligada com
 * {@code uptime.security.allow-private-targets=true} (ex.: monitoramento de serviços internos).
 */
@Component
public class UrlGuard {

    private final boolean allowPrivate;

    public UrlGuard(UptimeProperties props) {
        this.allowPrivate = props.security().allowPrivateTargets();
    }

    /** Validação barata (sem DNS), usada ao cadastrar: formato e hosts literais locais/privados. */
    public void validateConfigured(String url) {
        URI uri = parse(url);
        if (allowPrivate) {
            return;
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal")) {
            throw new IllegalArgumentException("Host local não permitido");
        }
        if (looksLikeIpLiteral(host)) {
            try {
                assertPublic(InetAddress.getByName(host));
            } catch (UnknownHostException e) {
                throw new IllegalArgumentException("Host inválido");
            }
        }
    }

    /** Validação completa, no momento da requisição: resolve o DNS e confere todos os IPs. */
    public void assertAllowed(URI uri) {
        if (uri.getHost() == null || !isHttp(uri)) {
            throw new IllegalArgumentException("URL inválida (use http:// ou https://)");
        }
        if (allowPrivate) {
            return;
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
                assertPublic(address);
            }
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("Host não resolvido: " + uri.getHost());
        }
    }

    private static URI parse(String url) {
        try {
            URI uri = new URI(url.trim());
            if (uri.getHost() == null || !isHttp(uri)) {
                throw new IllegalArgumentException("URL inválida (use http:// ou https://)");
            }
            return uri;
        } catch (java.net.URISyntaxException e) {
            throw new IllegalArgumentException("URL inválida");
        }
    }

    private static boolean isHttp(URI uri) {
        String scheme = uri.getScheme();
        return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
    }

    private static boolean looksLikeIpLiteral(String host) {
        return host.startsWith("[") || host.matches("[0-9.]+");
    }

    private static void assertPublic(InetAddress a) {
        byte[] b = a.getAddress();
        boolean cgnat = b.length == 4 && (b[0] & 0xFF) == 100 && (b[1] & 0xC0) == 64;      // 100.64.0.0/10
        boolean ula = b.length == 16 && (b[0] & 0xFE) == 0xFC;                              // fc00::/7
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress()
                || a.isSiteLocalAddress() || a.isMulticastAddress() || cgnat || ula) {
            throw new IllegalArgumentException("Destino em rede privada/local não permitido");
        }
    }
}
