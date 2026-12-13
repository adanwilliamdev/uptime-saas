package com.uptime.service;

import java.net.InetAddress;
import java.net.UnknownHostException;

import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;

/**
 * Fábrica de clientes HTTP anti-SSRF. O {@link DnsResolver} resolve o nome, valida <b>todos</b> os IPs
 * com o {@link UrlGuard} e devolve exatamente esses IPs ao cliente, que conecta neles. Assim não há
 * segunda resolução entre a validação e a conexão (fecha a janela de DNS rebinding).
 * Redirects não são seguidos automaticamente: quem chama decide e revalida cada destino.
 */
public final class SafeHttpClients {

    private SafeHttpClients() {
    }

    public static CloseableHttpClient create(UrlGuard guard) {
        DnsResolver resolver = new DnsResolver() {
            @Override
            public InetAddress[] resolve(String host) throws UnknownHostException {
                InetAddress[] addresses = InetAddress.getAllByName(host);
                guard.requireAllowed(addresses);
                return addresses;
            }

            @Override
            public String resolveCanonicalHostname(String host) throws UnknownHostException {
                return host;
            }
        };
        PoolingHttpClientConnectionManager manager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(resolver)
                .setMaxConnTotal(200)
                .setMaxConnPerRoute(20)
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(Timeout.ofSeconds(10))
                        .build())
                .build();
        return HttpClients.custom()
                .setConnectionManager(manager)
                .disableRedirectHandling()
                .disableAutomaticRetries()
                .disableCookieManagement()
                .setUserAgent("Uptime-SaaS/2.0")
                .build();
    }
}
