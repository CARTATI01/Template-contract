package com.bankati.user.service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.user.repository.UserRepository;

@Service
public class FailedAuthenticationAttemptService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long TEMPORARY_BLOCK_MINUTES = 15;

    private final UserRepository userRepository;

    public FailedAuthenticationAttemptService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(UUID userId) {
        Instant now = Instant.now();
        userRepository.recordFailedLoginAttempt(
                userId,
                MAX_FAILED_ATTEMPTS,
                now.plusSeconds(TEMPORARY_BLOCK_MINUTES * 60),
                now);
    }
}
