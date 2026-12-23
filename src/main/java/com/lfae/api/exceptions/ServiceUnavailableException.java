package com.lfae.api.exceptions;

import org.springframework.http.HttpStatus;

/** Something the request needs isn't set up on this server (503), e.g. image storage before R2. */
public class ServiceUnavailableException extends AppException {
    public ServiceUnavailableException(String message, String errorCode) {
        super(message, errorCode, HttpStatus.SERVICE_UNAVAILABLE);
    }
}
