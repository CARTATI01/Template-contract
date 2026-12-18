package com.bankati.user.exception;

import org.springframework.http.HttpStatus;

public class OtpDeliveryException extends BusinessException {

    public OtpDeliveryException() {
        super("OTP_DELIVERY_FAILED", HttpStatus.SERVICE_UNAVAILABLE, "Envoi du code d'activation indisponible");
    }
}
