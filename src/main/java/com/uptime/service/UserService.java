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

    public UserService(UserRepository users, PasswordEncoder encoder, TokenService tokens) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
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
        AppUser user = users.findByEmail(normalize(email)).orElse(null);
        if (user == null || !encoder.matches(rawPassword, user.getHashedPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Credenciais inválidas");
        }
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
