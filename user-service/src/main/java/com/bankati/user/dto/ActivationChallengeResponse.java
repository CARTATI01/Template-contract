package com.bankati.user.dto;

import java.time.Instant;

public record ActivationChallengeResponse(String challengeId, Instant expiresAt) {
}
