package com.uptime.service;

/** URL rejeitada por apontar para um destino não permitido (ex.: rede interna). */
public class UnsafeUrlException extends RuntimeException {

    public UnsafeUrlException(String message) {
        super(message);
    }
}
