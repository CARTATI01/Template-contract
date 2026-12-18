package com.bankati.user.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.user.domain.User;
import com.bankati.user.dto.TokenResponse;
import com.bankati.user.exception.AuthenticationFailedException;
import com.bankati.user.repository.UserRepository;
import com.bankati.user.security.AccessTokenService;

@Service
public class SuccessfulLoginService {

    private final UserRepository userRepository;
    private final AccessTokenService accessTokenService;

    public SuccessfulLoginService(UserRepository userRepository, AccessTokenService accessTokenService) {
        this.userRepository = userRepository;
        this.accessTokenService = accessTokenService;
    }

    @Transactional
    public TokenResponse issueToken(UUID userId) {
        User user = userRepository.findByIdForUpdate(userId)
                .filter(account -> !account.isBlocked()
                        && account.getStatus() == com.bankati.user.domain.UserStatus.ACTIVE)
                .orElseThrow(AuthenticationFailedException::new);
        user.resetFailedLoginAttempts();
        return accessTokenService.issueLoginToken(user);
    }
}
