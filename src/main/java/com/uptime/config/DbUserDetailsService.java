package com.uptime.config;

import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.uptime.repository.UserRepository;
import com.uptime.service.LoginAttemptService;
import com.uptime.service.UserService;

/** Autenticação da interface web (login por formulário) a partir da tabela de usuários. */
@Service
public class DbUserDetailsService implements UserDetailsService {

    private final UserRepository users;
    private final LoginAttemptService attempts;

    public DbUserDetailsService(UserRepository users, LoginAttemptService attempts) {
        this.users = users;
        this.attempts = attempts;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String key = UserService.normalize(username);
        if (attempts.isBlocked(key)) {
            throw new LockedException("Muitas tentativas de login");
        }
        return users.findByEmail(key)
                .map(u -> User.withUsername(u.getEmail()).password(u.getHashedPassword()).roles("USER").build())
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado"));
    }
}
