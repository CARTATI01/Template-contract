package com.bankati.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.bankati.user.domain.User;
import com.bankati.user.dto.ActivationChallengeResponse;
import com.bankati.user.dto.TokenResponse;
import com.bankati.user.exception.AuthenticationFailedException;
import com.bankati.user.repository.UserRepository;
import com.bankati.user.security.AccessTokenService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmailActivationService {

    private final UserRepository userRepository;
    private final OtpEmailSender emailSender;
    private final FailedAuthenticationAttemptService failedLoginService;
    private final AccessTokenService accessTokenService;
    private final byte[] jwtSecret;
    private final SecureRandom secureRandom = new SecureRandom();

    public EmailActivationService(
            UserRepository userRepository,
            OtpEmailSender emailSender,
            FailedAuthenticationAttemptService failedLoginService,
            AccessTokenService accessTokenService,
            @Value("${bankati.jwt.secret}") String jwtSecret) {
        this.userRepository = userRepository;
        this.emailSender = emailSender;
        this.failedLoginService = failedLoginService;
        this.accessTokenService = accessTokenService;
        this.jwtSecret = jwtSecret.getBytes(StandardCharsets.UTF_8);
    }

    @Transactional
    public ActivationChallengeResponse start(UUID userId) {
        User user = userRepository.findByIdForUpdate(userId)
                .filter(account -> !account.isBlocked()
                        && account.getStatus() == com.bankati.user.domain.UserStatus.PENDING_ACTIVATION
                        && account.getEmail() != null
                        && !account.getEmail().isBlank())
                .orElseThrow(AuthenticationFailedException::new);

        String code = "%06d".formatted(secureRandom.nextInt(1_000_000));
        emailSender.send(user.getEmail(), code);
        Instant expiresAt = Instant.now().plusSeconds(AccessTokenService.ACTIVATION_CHALLENGE_SECONDS);
        String challengeId = accessTokenService.issueActivationChallenge(userId, otpDigest(userId, code));
        return new ActivationChallengeResponse(challengeId, expiresAt);
    }

    @Transactional
    public TokenResponse verify(String challengeId, String code) {
        AccessTokenService.ActivationChallenge challenge;
        try {
            challenge = accessTokenService.verifyActivationChallenge(challengeId);
        } catch (com.bankati.user.security.JwtVerificationException exception) {
            throw new AuthenticationFailedException();
        }
        User user = userRepository.findByIdForUpdate(challenge.userId())
                .filter(account -> !account.isBlocked()
                        && account.getStatus() == com.bankati.user.domain.UserStatus.PENDING_ACTIVATION)
                .orElseThrow(AuthenticationFailedException::new);

        String submittedDigest = otpDigest(user.getId(), code);
        if (!MessageDigest.isEqual(
                challenge.otpDigest().getBytes(StandardCharsets.US_ASCII),
                submittedDigest.getBytes(StandardCharsets.US_ASCII))) {
            failedLoginService.recordFailure(user.getId());
            throw new AuthenticationFailedException();
        }

        user.activate();
        return accessTokenService.issueLoginToken(user);
    }

    private String otpDigest(UUID userId, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(jwtSecret, "HmacSHA256"));
            byte[] input = ("cartati-email-activation:" + userId + ":" + code)
                    .getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(mac.doFinal(input));
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to calculate activation code digest", exception);
        }
    }
}
