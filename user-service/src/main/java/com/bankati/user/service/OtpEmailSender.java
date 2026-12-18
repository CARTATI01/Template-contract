package com.bankati.user.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.bankati.user.exception.OtpDeliveryException;

@Component
public class OtpEmailSender {

    private final JavaMailSender mailSender;
    private final String fromAddress;

    public OtpEmailSender(
            JavaMailSender mailSender,
            @Value("${bankati.mail.from}") String fromAddress) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    public void send(String recipient, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(recipient);
        message.setSubject("Code d'activation CARTATI");
        message.setText("Votre code d'activation est " + code + ". Il expire dans 5 minutes.");
        try {
            mailSender.send(message);
        } catch (MailException exception) {
            throw new OtpDeliveryException();
        }
    }
}
