package com.uptime.service;

import java.net.InetAddress;
import java.net.Proxy;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;

import okhttp3.Dns;
import okhttp3.OkHttpClient;

/**
 * Cliente HTTP à prova de DNS rebinding. O resolvedor DNS do cliente valida os endereços e é o
 * próprio caminho da conexão: não há uma segunda resolução entre a validação e o connect.
 * Redirects não são seguidos (quem chama decide e revalida cada destino) e proxies são ignorados,
 * para que nada contorne o resolvedor. TLS segue validando certificado e SNI pelo nome do host.
 *
 * <p>IPs literais na URL não passam pelo resolvedor do OkHttp; por isso quem chama também usa
 * {@link UrlGuard#checkResolved(java.net.URI)} antes de cada requisição.
 */
public final class SafeHttp {

    private SafeHttp() {
    }

    public static OkHttpClient client(UrlGuard guard) {
        return new OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .proxy(Proxy.NO_PROXY)
                .connectTimeout(Duration.ofSeconds(10))
                .dns(new GuardedDns(guard))
                .build();
    }

    /** True se a falha (ou alguma de suas causas) foi um bloqueio de destino interno. */
    public static boolean isBlocked(Throwable t) {
        for (Throwable cur = t; cur != null; cur = cur.getCause()) {
            if (cur instanceof BlockedHostException || cur instanceof UnsafeUrlException) {
                return true;
            }
            if (cur.getCause() == cur) {
                break;
            }
        }
        return false;
    }

    private static final class GuardedDns implements Dns {

        private final UrlGuard guard;

        GuardedDns(UrlGuard guard) {
            this.guard = guard;
        }

        @Override
        public List<InetAddress> lookup(String hostname) throws UnknownHostException {
            return List.of(guard.resolvePublic(hostname));
        }
    }
}
