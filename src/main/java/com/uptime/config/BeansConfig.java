package com.uptime.config;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.uptime.service.LoginAttemptService;
import com.uptime.service.UrlGuard;

@Configuration
public class BeansConfig {

    private static final Logger log = LoggerFactory.getLogger(BeansConfig.class);

    @Bean
    UrlGuard urlGuard(UptimeProperties props) {
        if (props.checks().allowPrivateTargets()) {
            log.warn("uptime.checks.allow-private-targets=true: monitores e webhooks podem acessar a rede interna.");
        }
        return new UrlGuard(props.checks().allowPrivateTargets());
    }

    @Bean
    LoginAttemptService loginAttemptService(UptimeProperties props) {
        return new LoginAttemptService(props.login().maxFailures(),
                Duration.ofMinutes(props.login().lockMinutes()), Clock.systemUTC());
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static SecretKey key(UptimeProperties props) {
        byte[] bytes = props.security().secretKey().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("uptime.security.secret-key (SECRET_KEY) precisa ter ao menos 32 caracteres");
        }
        String raw = props.security().secretKey();
        if (raw.startsWith("change-me-in-production") || raw.startsWith("troque-esta-chave")) {
            log.warn("SECRET_KEY está com o valor padrão de exemplo. Defina uma chave exclusiva antes de usar em produção.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(UptimeProperties props) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key(props)));
    }

    @Bean
    JwtDecoder jwtDecoder(UptimeProperties props) {
        return NimbusJwtDecoder.withSecretKey(key(props)).macAlgorithm(MacAlgorithm.HS256).build();
    }
}
