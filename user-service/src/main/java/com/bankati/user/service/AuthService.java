package com.bankati.user.service;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.user.domain.User;
import com.bankati.user.dto.ActivationChallengeResponse;
import com.bankati.user.dto.ChangePasswordRequest;
import com.bankati.user.dto.LoginRequest;
import com.bankati.user.dto.TokenResponse;
import com.bankati.user.exception.AuthenticationFailedException;
import com.bankati.user.exception.InvalidPasswordChangeException;
import com.bankati.user.repository.UserRepository;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final FailedAuthenticationAttemptService failedAuthenticationAttemptService;
    private final SuccessfulLoginService successfulLoginService;
    private final EmailActivationService emailActivationService;
    private final String unknownUserPasswordHash;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            FailedAuthenticationAttemptService failedAuthenticationAttemptService,
            SuccessfulLoginService successfulLoginService,
            EmailActivationService emailActivationService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.failedAuthenticationAttemptService = failedAuthenticationAttemptService;
        this.successfulLoginService = successfulLoginService;
        this.emailActivationService = emailActivationService;
        this.unknownUserPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public LoginResult login(LoginRequest request) {
        User user = userRepository.findByPhoneNumber(request.phoneNumber()).orElse(null);
        if (user == null) {
            passwordEncoder.matches(request.password(), unknownUserPasswordHash);
            throw new AuthenticationFailedException();
        }

        if (user.isBlocked()) {
            throw new AuthenticationFailedException();
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            failedAuthenticationAttemptService.recordFailure(user.getId());
            log.info("Échec de connexion pour l'utilisateur id={}", user.getId());
            throw new AuthenticationFailedException();
        }

        if (user.getStatus() == com.bankati.user.domain.UserStatus.PENDING_ACTIVATION) {
            if (user.getEmail() == null || user.getEmail().isBlank()) {
                throw new AuthenticationFailedException();
            }
            return LoginResult.activation(emailActivationService.start(user.getId()));
        }
        return LoginResult.token(successfulLoginService.issueToken(user.getId()));
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = userRepository.findByIdForUpdate(userId)
                .filter(account -> !account.isBlocked())
                .orElseThrow(AuthenticationFailedException::new);

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            failedAuthenticationAttemptService.recordFailure(user.getId());
            throw new AuthenticationFailedException();
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new InvalidPasswordChangeException("Le nouveau mot de passe doit être différent de l'actuel");
        }

        user.changePassword(passwordEncoder.encode(request.newPassword()));
        log.info("Mot de passe changé id={}", userId);
    }

    public record LoginResult(
            ActivationChallengeResponse activationChallenge,
            TokenResponse token) {

        static LoginResult activation(ActivationChallengeResponse challenge) {
            return new LoginResult(challenge, null);
        }

        static LoginResult token(TokenResponse token) {
            return new LoginResult(null, token);
        }
    }
}
