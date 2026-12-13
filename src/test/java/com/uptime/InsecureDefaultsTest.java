package com.uptime;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.uptime.config.InsecureDefaults;

class InsecureDefaultsTest {

    private static final String STRONG = "k8Zr2pQ9vLx0TgYw3NbHs7UeDfJm1CaO5iRtXy6VnKq4";

    private static MockEnvironment env(String... profiles) {
        MockEnvironment e = new MockEnvironment();
        e.setActiveProfiles(profiles);
        return e;
    }

    @Test
    void recusaSegredoVazioOuAusente() {
        assertThatThrownBy(() -> InsecureDefaults.checkSecretKey("", env()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("SECRET_KEY");
        assertThatThrownBy(() -> InsecureDefaults.checkSecretKey(null, env("prod")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void recusaSegredoCurtoInclusiveEmDev() {
        assertThatThrownBy(() -> InsecureDefaults.checkSecretKey("curta", env("dev")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("32");
    }

    @Test
    void recusaSegredosDeExemploForaDeDevETest() {
        for (String example : new String[] {
                "change-me-in-production-please-use-32+chars",
                "troque-esta-chave-por-uma-com-32-caracteres-ou-mais",
                "dev-only-insecure-key-do-not-use-in-production"}) {
            assertThatThrownBy(() -> InsecureDefaults.checkSecretKey(example, env()))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("exemplo");
            assertThatThrownBy(() -> InsecureDefaults.checkSecretKey(example, env("prod")))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void toleraSegredoDeExemploEmDevETest() {
        String example = "dev-only-insecure-key-do-not-use-in-production";
        assertThatCode(() -> InsecureDefaults.checkSecretKey(example, env("dev"))).doesNotThrowAnyException();
        assertThatCode(() -> InsecureDefaults.checkSecretKey(example, env("test"))).doesNotThrowAnyException();
    }

    @Test
    void aceitaSegredoForteEmProducao() {
        assertThatCode(() -> InsecureDefaults.checkSecretKey(STRONG, env("prod"))).doesNotThrowAnyException();
    }

    @Test
    void recusaSenhaDeBancoAusenteOuPadraoEmProducao() {
        for (String weak : new String[] {null, "", "uptime_secret", "troque-por-uma-senha-forte", "POSTGRES"}) {
            assertThatThrownBy(() -> InsecureDefaults.checkDatabasePassword(weak, env()))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("DATABASE_PASSWORD");
        }
    }

    @Test
    void aceitaSenhaDeBancoForteEPadraoEmDev() {
        assertThatCode(() -> InsecureDefaults.checkDatabasePassword("x7Qd-91LmPz3vTa8", env("prod")))
                .doesNotThrowAnyException();
        assertThatCode(() -> InsecureDefaults.checkDatabasePassword("uptime_secret", env("dev")))
                .doesNotThrowAnyException();
        assertThatCode(() -> InsecureDefaults.checkDatabasePassword("", env("test"))).doesNotThrowAnyException();
    }
}
