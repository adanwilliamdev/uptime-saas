package com.uptime.config;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Impede subir a aplicação com segredos ausentes ou com valores de exemplo. Nos profiles
 * {@code dev} e {@code test} as checagens de placeholder são ignoradas (o tamanho mínimo da
 * chave JWT continua valendo).
 */
@Component
public class SecretsValidator implements InitializingBean {

    private static final Set<String> PLACEHOLDER_MARKERS = Set.of("change-me", "troque", "dev-only", "changeme");
    private static final Set<String> WEAK_DB_PASSWORDS = Set.of("", "uptime_secret", "postgres", "password", "changeme");

    private final UptimeProperties props;
    private final Environment env;

    public SecretsValidator(UptimeProperties props, Environment env) {
        this.props = props;
        this.env = env;
    }

    @Override
    public void afterPropertiesSet() {
        if (env.acceptsProfiles(Profiles.of("dev", "test"))) {
            return;
        }
        String key = props.security().secretKey();
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("SECRET_KEY não definido. Gere uma chave com: openssl rand -base64 48");
        }
        if (key.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("SECRET_KEY precisa ter ao menos 32 caracteres");
        }
        String lower = key.toLowerCase(Locale.ROOT);
        if (PLACEHOLDER_MARKERS.stream().anyMatch(lower::contains)) {
            throw new IllegalStateException("SECRET_KEY está com um valor de exemplo. Defina uma chave exclusiva.");
        }
        String dbPassword = env.getProperty("spring.datasource.password", "");
        if (WEAK_DB_PASSWORDS.contains(dbPassword.toLowerCase(Locale.ROOT))) {
            throw new IllegalStateException(
                    "DATABASE_PASSWORD ausente ou com valor padrão/fraco. Defina uma senha forte para o banco.");
        }
    }
}
