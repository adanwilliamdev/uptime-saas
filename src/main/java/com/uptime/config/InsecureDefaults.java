package com.uptime.config;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;

/**
 * Impede que a aplicação suba fora de desenvolvimento com segredos ausentes ou de exemplo
 * (chave JWT e senha do banco). Nos profiles {@code dev} e {@code test} os valores de exemplo
 * são aceitos, apenas com um aviso no log.
 */
public final class InsecureDefaults {

    private static final Logger log = LoggerFactory.getLogger(InsecureDefaults.class);

    /** Profiles em que valores de exemplo são tolerados. */
    static final Set<String> RELAXED_PROFILES = Set.of("dev", "test");

    private static final List<String> EXAMPLE_SECRET_PREFIXES = List.of(
            "change-me-in-production", "troque-esta-chave", "troque-por", "dev-only-insecure-key");

    private static final Set<String> WEAK_DB_PASSWORDS = Set.of(
            "uptime_secret", "troque-por-uma-senha-forte", "password", "postgres", "changeme");

    private InsecureDefaults() {
    }

    public static boolean relaxed(Environment env) {
        return Arrays.stream(env.getActiveProfiles()).anyMatch(RELAXED_PROFILES::contains);
    }

    /** Valida a chave de assinatura JWT e a devolve. Lança {@link IllegalStateException} se for inaceitável. */
    public static String checkSecretKey(String secret, Environment env) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("SECRET_KEY não definido. Defina uma chave exclusiva com pelo menos "
                    + "32 caracteres (ex.: openssl rand -base64 48). Para desenvolvimento local, execute com o "
                    + "profile 'dev'.");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("SECRET_KEY precisa ter ao menos 32 caracteres");
        }
        String lower = secret.toLowerCase(Locale.ROOT);
        if (EXAMPLE_SECRET_PREFIXES.stream().anyMatch(lower::startsWith)) {
            if (!relaxed(env)) {
                throw new IllegalStateException("SECRET_KEY está com um valor de exemplo/padrão, que é público. "
                        + "Gere uma chave exclusiva (openssl rand -base64 48) e defina SECRET_KEY.");
            }
            log.warn("SECRET_KEY de exemplo em uso (profile {}). Nunca use isto em produção.",
                    Arrays.toString(env.getActiveProfiles()));
        }
        return secret;
    }

    /** Rejeita senha de banco ausente ou padrão fora dos profiles de desenvolvimento/teste. */
    public static void checkDatabasePassword(String password, Environment env) {
        boolean blank = password == null || password.isBlank();
        boolean weak = blank || WEAK_DB_PASSWORDS.contains(password.toLowerCase(Locale.ROOT));
        if (!weak) {
            return;
        }
        if (!relaxed(env)) {
            throw new IllegalStateException("DATABASE_PASSWORD não definido ou usa uma senha padrão/fraca. "
                    + "Defina uma senha forte para o banco (e a mesma em POSTGRES_PASSWORD).");
        }
        if (!blank) {
            log.warn("Senha de banco padrão em uso (profile {}). Nunca use isto em produção.",
                    Arrays.toString(env.getActiveProfiles()));
        }
    }
}
