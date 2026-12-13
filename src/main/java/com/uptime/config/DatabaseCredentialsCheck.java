package com.uptime.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Falha a inicialização se a senha do banco for ausente/padrão fora de dev e test. */
@Component
public class DatabaseCredentialsCheck {

    public DatabaseCredentialsCheck(Environment env, @Value("${spring.datasource.password:}") String password) {
        InsecureDefaults.checkDatabasePassword(password, env);
    }
}
