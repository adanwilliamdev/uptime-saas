package com.uptime.config;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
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

    /** Chave HMAC do JWT. A aplicação não sobe com chave ausente, curta ou de exemplo (exceto em dev/test). */
    @Bean
    SecretKey jwtSecretKey(UptimeProperties props, Environment env) {
        String secret = InsecureDefaults.checkSecretKey(props.security().secretKey(), env);
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
    }

    /** Além de assinatura e validade, exige as claims {@code iss} e {@code aud} esperadas. */
    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSecretKey, UptimeProperties props) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256).build();
        String audience = props.security().audience();
        OAuth2TokenValidator<Jwt> audienceValidator = new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                aud -> aud != null && aud.contains(audience));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(props.security().issuer()), audienceValidator));
        return decoder;
    }
}
