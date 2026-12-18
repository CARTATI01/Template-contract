package com.bankati.user.exception;

import org.springframework.http.HttpStatus;

public class InvalidPaginationException extends BusinessException {

    public InvalidPaginationException(String detail) {
        super("INVALID_PAGINATION", HttpStatus.BAD_REQUEST, detail);
    }
}
