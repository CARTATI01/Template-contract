package com.bankati.user.security;

public class JwtVerificationException extends RuntimeException {

    public JwtVerificationException() {
        super("Invalid bearer token");
    }

    public JwtVerificationException(Throwable cause) {
        super("Invalid bearer token", cause);
    }
}
