package com.bankati.user.security;

import java.util.UUID;

import com.bankati.user.domain.Role;

public record JwtPrincipal(UUID userId, Role role, String scope) {
}
