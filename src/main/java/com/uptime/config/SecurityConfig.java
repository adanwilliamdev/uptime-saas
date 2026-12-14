package com.uptime.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;

import com.uptime.ui.LoginView;
import com.vaadin.flow.spring.security.VaadinWebSecurity;

/**
 * Duas cadeias de segurança:
 * <ol>
 *   <li>{@code /api/**}: API REST stateless protegida por JWT (Bearer).</li>
 *   <li>Restante: interface Vaadin com login por formulário e sessão.</li>
 * </ol>
 */
@EnableWebSecurity
@Configuration
public class SecurityConfig extends VaadinWebSecurity {

    @Bean
    @Order(1)
    SecurityFilterChain apiFilterChain(HttpSecurity http) throws Exception {
        http.securityMatcher(new AntPathRequestMatcher("/api/**"))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(new AntPathRequestMatcher("/api/v1/auth/register"),
                                new AntPathRequestMatcher("/api/v1/auth/login"),
                                new AntPathRequestMatcher("/api/v1/auth/refresh"),
                                new AntPathRequestMatcher("/api/v1/auth/logout"),
                                new AntPathRequestMatcher("/api/v1/public/**")).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
        return http.build();
    }

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        // /health e /metrics ficam na porta de gerenciamento (management.server.port), não nesta cadeia.
        // /status/** é a página de status pública (somente leitura, sem login).
        http.authorizeHttpRequests(a -> a.requestMatchers(new AntPathRequestMatcher("/health/**"),
                new AntPathRequestMatcher("/status/**")).permitAll());
        super.configure(http);
        setLoginView(http, LoginView.class);
    }
}
