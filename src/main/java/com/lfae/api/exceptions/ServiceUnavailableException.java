package com.lfae.api.exceptions;

import org.springframework.http.HttpStatus;

/** Something the request needs isn't answering (503), e.g. R2 when a photo is uploaded. */
public class ServiceUnavailableException extends AppException {
    public ServiceUnavailableException(String message, String errorCode) {
        super(message, errorCode, HttpStatus.SERVICE_UNAVAILABLE);
    }
}
