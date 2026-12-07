package com.uptime.service;

import org.springframework.http.HttpStatus;

/** Erro de negócio com status HTTP, usado tanto pela API REST quanto pela interface. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String detail) {
        super(detail);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
