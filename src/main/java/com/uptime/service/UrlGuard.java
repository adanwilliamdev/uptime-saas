package com.uptime.service;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Locale;

/**
 * Proteção contra SSRF: impede que monitores e webhooks cadastrados por usuários façam o
 * servidor acessar a rede interna (localhost, IPs privados, link-local/metadata de nuvem etc.).
 *
 * <p>Há duas verificações:
 * <ul>
 *   <li>{@link #checkSyntax(String)}: rápida, <b>sem DNS</b>; usada ao cadastrar/editar.</li>
 *   <li>{@link #checkResolved(URI)}: resolve o host e valida <b>todos</b> os IPs; usada a cada
 *       requisição (inclusive a cada redirect) e antes de enviar webhooks. Cobre IPs literais.</li>
 *   <li>{@link #resolvePublic(String)}: usada como <b>resolvedor DNS do cliente HTTP</b>
 *       ({@link SafeHttp}). Os endereços validados são exatamente os usados na conexão, o que
 *       elimina a janela de DNS rebinding entre "validar" e "conectar".</li>
 * </ul>
 */
public final class UrlGuard {

    private final boolean allowPrivateTargets;

    public UrlGuard(boolean allowPrivateTargets) {
        this.allowPrivateTargets = allowPrivateTargets;
    }

    /** Validação sem consulta DNS. */
    public void checkSyntax(String url) {
        URI uri = parse(url);
        if (allowPrivateTargets) {
            return;
        }
        String host = hostOf(uri);
        if (host.equals("localhost") || host.endsWith(".localhost")) {
            throw blocked();
        }
        if (looksNumeric(host)) {
            try {
                if (isForbidden(InetAddress.getByName(host))) {
                    throw blocked();
                }
            } catch (UnknownHostException ignored) {
                // não era um IP literal; a verificação em tempo de execução cobre o caso
            }
        }
    }

    /** Resolve o host e rejeita se qualquer endereço for interno. Lança {@link UnknownHostException} se não resolver. */
    public void checkResolved(URI uri) throws UnknownHostException {
        requireHttp(uri);
        if (allowPrivateTargets) {
            return;
        }
        for (InetAddress address : InetAddress.getAllByName(hostOf(uri))) {
            if (isForbidden(address)) {
                throw blocked();
            }
        }
    }

    /**
     * Resolve o host e devolve os endereços, rejeitando com {@link BlockedHostException} se algum for
     * interno. Deve ser o único caminho de resolução do cliente HTTP.
     */
    public InetAddress[] resolvePublic(String host) throws UnknownHostException {
        InetAddress[] addresses = InetAddress.getAllByName(host);
        if (!allowPrivateTargets) {
            for (InetAddress address : addresses) {
                if (isForbidden(address)) {
                    throw new BlockedHostException(blocked().getMessage());
                }
            }
        }
        return addresses;
    }

    // ---------------------------------------------------------------- internos

    private static URI parse(String url) {
        if (url == null || url.isBlank()) {
            throw new UnsafeUrlException("URL vazia");
        }
        URI uri;
        try {
            uri = new URI(url.trim());
        } catch (URISyntaxException e) {
            throw new UnsafeUrlException("URL inválida");
        }
        requireHttp(uri);
        hostOf(uri);
        return uri;
    }

    private static void requireHttp(URI uri) {
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw new UnsafeUrlException("A URL deve começar com http:// ou https://");
        }
    }

    private static String hostOf(URI uri) {
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new UnsafeUrlException("URL sem host válido");
        }
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        host = host.toLowerCase(Locale.ROOT);
        return host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
    }

    /** IPv6 literal ou algo que pode ser IPv4 em notação numérica (decimal, hex, octal). */
    private static boolean looksNumeric(String host) {
        return host.indexOf(':') >= 0 || host.matches("[0-9a-fA-FxX.]+");
    }

    private static UnsafeUrlException blocked() {
        return new UnsafeUrlException("Destino não permitido: endereços internos/privados são bloqueados");
    }

    static boolean isForbidden(InetAddress a) {
        if (a.isAnyLocalAddress() || a.isLoopbackAddress() || a.isLinkLocalAddress()
                || a.isSiteLocalAddress() || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (b.length == 4) {
            int b0 = b[0] & 0xff;
            int b1 = b[1] & 0xff;
            int b2 = b[2] & 0xff;
            return b0 == 0                                  // 0.0.0.0/8
                    || (b0 == 100 && b1 >= 64 && b1 <= 127) // 100.64.0.0/10 (CGNAT, inclui metadata da Alibaba)
                    || (b0 == 192 && b1 == 0 && b2 == 0)    // 192.0.0.0/24
                    || (b0 == 198 && (b1 == 18 || b1 == 19)) // 198.18.0.0/15
                    || b0 >= 240;                           // reservado + broadcast
        }
        if (b.length == 16) {
            if ((b[0] & 0xfe) == 0xfc) {                    // fc00::/7 (unique local)
                return true;
            }
            boolean mapped = true;                          // ::ffff:a.b.c.d
            for (int i = 0; i < 10; i++) {
                mapped &= b[i] == 0;
            }
            if (mapped && b[10] == (byte) 0xff && b[11] == (byte) 0xff) {
                try {
                    return isForbidden(InetAddress.getByAddress(Arrays.copyOfRange(b, 12, 16)));
                } catch (UnknownHostException e) {
                    return true;
                }
            }
        }
        return false;
    }
}
