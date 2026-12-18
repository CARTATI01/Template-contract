package com.bankati.user.web;

import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.user.dto.ChangePasswordRequest;
import com.bankati.user.dto.LoginRequest;
import com.bankati.user.dto.TokenResponse;
import com.bankati.user.dto.ActivationChallengeResponse;
import com.bankati.user.dto.ActivationVerificationRequest;
import com.bankati.user.security.CurrentUserProvider;
import com.bankati.user.service.AuthService;
import com.bankati.user.service.EmailActivationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentification")
public class AuthController {

    private final AuthService authService;
    private final CurrentUserProvider currentUserProvider;
    private final EmailActivationService emailActivationService;

    public AuthController(
            AuthService authService,
            CurrentUserProvider currentUserProvider,
            EmailActivationService emailActivationService) {
        this.authService = authService;
        this.currentUserProvider = currentUserProvider;
        this.emailActivationService = emailActivationService;
    }

    @PostMapping("/login")
    @Operation(summary = "Connexion et émission directe d'un JWT")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        AuthService.LoginResult result = authService.login(request);
        if (result.activationChallenge() != null) {
            return ResponseEntity.accepted().body(result.activationChallenge());
        }
        return ResponseEntity.ok(result.token());
    }

    @PostMapping("/activation/verify")
    @Operation(summary = "Valider l'OTP unique de première activation")
    public TokenResponse verifyActivation(@Valid @RequestBody ActivationVerificationRequest request) {
        return emailActivationService.verify(request.challengeId(), request.code());
    }

    @PostMapping("/change-password")
    @Operation(summary = "Changer son mot de passe (obligatoire à la première connexion)")
    @SecurityRequirement(name = "BearerAuth")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request) {
        UUID userId = currentUserProvider.resolveForPasswordChange().id();
        authService.changePassword(userId, request);
        return ResponseEntity.noContent().build();
    }

}
