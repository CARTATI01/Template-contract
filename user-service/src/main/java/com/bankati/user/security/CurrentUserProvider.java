package com.bankati.user.security;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.user.domain.User;
import com.bankati.user.exception.AuthenticationFailedException;
import com.bankati.user.exception.PasswordChangeRequiredException;
import com.bankati.user.exception.UnauthenticatedException;
import com.bankati.user.repository.UserRepository;

@Component
public class CurrentUserProvider {

    private final UserRepository userRepository;

    public CurrentUserProvider(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public AuthenticatedUser resolve() {
        return resolve(false);
    }

    @Transactional(readOnly = true)
    public AuthenticatedUser resolveForPasswordChange() {
        return resolve(true);
    }

    private AuthenticatedUser resolve(boolean passwordChangeEndpoint) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof org.springframework.security.authentication.UsernamePasswordAuthenticationToken)
                || !authentication.isAuthenticated()) {
            throw new UnauthenticatedException();
        }
        if (!(authentication.getPrincipal() instanceof JwtPrincipal principal)) {
            throw new UnauthenticatedException();
        }

        UUID userId = principal.userId();
        User user = userRepository.findById(userId).orElseThrow(UnauthenticatedException::new);
        if (user.isBlocked() || principal.role() != user.getRole()) {
            throw new AuthenticationFailedException();
        }

        boolean restrictedToken = AccessTokenService.PASSWORD_CHANGE_SCOPE.equals(principal.scope());
        if (user.isMustChangePassword() && (!passwordChangeEndpoint || !restrictedToken)) {
            throw new PasswordChangeRequiredException();
        }
        if (restrictedToken && !user.isMustChangePassword()) {
            throw new AuthenticationFailedException();
        }
        return new AuthenticatedUser(user.getId(), user.getRole());
    }
}
