package com.bankati.user.exception;

import org.springframework.http.HttpStatus;

public class AuthenticationFailedException extends BusinessException {

    public AuthenticationFailedException() {
        super("AUTHENTICATION_FAILED", HttpStatus.UNAUTHORIZED, "Authentification impossible");
    }
}
