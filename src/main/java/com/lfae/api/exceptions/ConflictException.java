package com.lfae.api.exceptions;

import org.springframework.http.HttpStatus;

/** The request is valid but clashes with what is stored (409), e.g. an email already in use. */
public class ConflictException extends AppException {
    /** The message is logged: never put personal data such as an email in it. */
    public ConflictException(String message, String errorCode) {
        super(message, errorCode, HttpStatus.CONFLICT);
    }
}
