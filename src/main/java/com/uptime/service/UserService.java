package com.uptime.service;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.uptime.domain.AppUser;
import com.uptime.repository.UserRepository;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final LoginAttemptService attempts;

    public UserService(UserRepository users, PasswordEncoder encoder, TokenService tokens,
                       LoginAttemptService attempts) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.attempts = attempts;
    }

    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public AppUser register(String email, String rawPassword) {
        String normalized = normalize(email);
        if (users.existsByEmail(normalized)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email já cadastrado");
        }
        try {
            return users.saveAndFlush(new AppUser(normalized, encoder.encode(rawPassword)));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email já cadastrado");
        }
    }

    /** Valida as credenciais e devolve um token JWT. */
    public String authenticate(String email, String rawPassword) {
        String key = normalize(email);
        if (attempts.isBlocked(key)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Muitas tentativas de login. Tente novamente em alguns minutos.");
        }
        AppUser user = users.findByEmail(key).orElse(null);
        if (user == null || !encoder.matches(rawPassword, user.getHashedPassword())) {
            attempts.recordFailure(key);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Credenciais inválidas");
        }
        attempts.recordSuccess(key);
        return tokens.createAccessToken(user.getId());
    }

    public Optional<AppUser> findByEmail(String email) {
        return users.findByEmail(normalize(email));
    }

    public AppUser requireById(UUID id) {
        return users.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Usuário não encontrado"));
    }
}
