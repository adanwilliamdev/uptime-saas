package com.uptime.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.uptime.config.UptimeProperties;

/** Emissão de tokens de acesso JWT (HS256) para a API REST. */
@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final UptimeProperties props;

    public TokenService(JwtEncoder encoder, UptimeProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    public long accessTokenSeconds() {
        return props.security().accessTokenExpireMinutes() * 60L;
    }

    public String createAccessToken(UUID userId) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.security().issuer())
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plus(props.security().accessTokenExpireMinutes(), ChronoUnit.MINUTES))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
