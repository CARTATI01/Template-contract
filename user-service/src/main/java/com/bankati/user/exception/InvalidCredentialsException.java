package com.bankati.user.exception;

import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends BusinessException {

    public InvalidCredentialsException() {
        super("AUTHENTICATION_FAILED", HttpStatus.UNAUTHORIZED, "Authentification impossible");
    }
}
