package com.uptime.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;

import com.uptime.ui.LoginView;
import com.vaadin.flow.spring.security.VaadinWebSecurity;

/**
 * Três cadeias de segurança:
 * <ol>
 *   <li>{@code /metrics}: HTTP Basic com credenciais próprias ({@code uptime.metrics.*}).</li>
 *   <li>{@code /api/**}: API REST stateless protegida por JWT (Bearer).</li>
 *   <li>Restante: interface Vaadin com login por formulário e sessão.</li>
 * </ol>
 */
@EnableWebSecurity
@Configuration
public class SecurityConfig extends VaadinWebSecurity {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    /**
     * Métricas Prometheus expõem detalhes internos, então exigem autenticação. Sem
     * {@code METRICS_PASSWORD} o endpoint fica bloqueado para todos.
     */
    @Bean
    @Order(0)
    SecurityFilterChain metricsFilterChain(HttpSecurity http, UptimeProperties props, PasswordEncoder encoder)
            throws Exception {
        http.securityMatcher(new AntPathRequestMatcher("/metrics/**"))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        UptimeProperties.Metrics metrics = props.metrics();
        if (metrics.password() == null || metrics.password().isBlank()) {
            log.warn("METRICS_PASSWORD não definido: /metrics está bloqueado.");
            http.authorizeHttpRequests(a -> a.anyRequest().denyAll());
            return http.build();
        }

        UserDetails scraper = User.withUsername(metrics.username())
                .password(encoder.encode(metrics.password()))
                .roles("METRICS")
                .build();
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(new InMemoryUserDetailsManager(scraper));
        provider.setPasswordEncoder(encoder);
        // autenticação isolada: usuários do sistema não entram em /metrics
        http.getSharedObject(AuthenticationManagerBuilder.class).parentAuthenticationManager(null);
        http.authenticationProvider(provider);

        http.authorizeHttpRequests(a -> a.anyRequest().hasRole("METRICS"))
                .httpBasic(Customizer.withDefaults());
        return http.build();
    }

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
                                new AntPathRequestMatcher("/api/v1/auth/logout")).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
        return http.build();
    }

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(a -> a.requestMatchers(new AntPathRequestMatcher("/health/**")).permitAll());
        super.configure(http);
        setLoginView(http, LoginView.class);
    }
}
