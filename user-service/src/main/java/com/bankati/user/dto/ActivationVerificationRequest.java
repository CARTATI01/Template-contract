package com.bankati.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ActivationVerificationRequest(
        @NotBlank @Size(max = 8192) String challengeId,
        @NotBlank @Pattern(regexp = "^[0-9]{6}$") String code
) {
}
