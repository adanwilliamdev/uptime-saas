package com.uptime.service;

import java.net.UnknownHostException;

/**
 * Host cujo DNS aponta para um endereço interno/privado. Estende {@link UnknownHostException}
 * para poder ser lançada de dentro do resolvedor DNS do cliente HTTP.
 */
public class BlockedHostException extends UnknownHostException {

    public BlockedHostException(String message) {
        super(message);
    }
}
