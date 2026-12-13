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
    private final LoginAttemptService attempts;
    /** Hash descartável: usado quando o e-mail não existe, para o tempo de resposta não revelar isso. */
    private final String timingEqualizerHash;

    public UserService(UserRepository users, PasswordEncoder encoder, LoginAttemptService attempts) {
        this.users = users;
        this.encoder = encoder;
        this.attempts = attempts;
        this.timingEqualizerHash = encoder.encode("timing-equalizer-" + UUID.randomUUID());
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

    /** Valida as credenciais e devolve o usuário autenticado (a emissão de tokens é feita pelo chamador). */
    public AppUser authenticate(String email, String rawPassword) {
        String key = normalize(email);
        if (attempts.isBlocked(key)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                    "Muitas tentativas de login. Tente novamente em alguns minutos.");
        }
        AppUser user = users.findByEmail(key).orElse(null);
        // sempre executa uma comparação BCrypt, exista o usuário ou não
        boolean matches = encoder.matches(rawPassword, user != null ? user.getHashedPassword() : timingEqualizerHash);
        if (user == null || !matches) {
            attempts.recordFailure(key);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Credenciais inválidas");
        }
        attempts.recordSuccess(key);
        return user;
    }

    public Optional<AppUser> findByEmail(String email) {
        return users.findByEmail(normalize(email));
    }

    public AppUser requireById(UUID id) {
        return users.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Usuário não encontrado"));
    }
}
