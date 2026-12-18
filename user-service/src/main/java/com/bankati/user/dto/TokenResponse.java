package com.bankati.user.dto;

public record TokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        boolean passwordChangeRequired
) {
}
