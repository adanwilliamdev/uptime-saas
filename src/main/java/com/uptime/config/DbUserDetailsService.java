package com.uptime.config;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.uptime.repository.UserRepository;
import com.uptime.service.UserService;

/** Autenticação da interface web (login por formulário) a partir da tabela de usuários. */
@Service
public class DbUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    public DbUserDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return users.findByEmail(UserService.normalize(username))
                .map(u -> User.withUsername(u.getEmail()).password(u.getHashedPassword()).roles("USER").build())
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado"));
    }
}
