package com.bankati.user.web;

import java.util.UUID;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.user.domain.Role;
import com.bankati.user.dto.CreateUserRequest;
import com.bankati.user.dto.CreatedUserResponse;
import com.bankati.user.dto.UserResponse;
import com.bankati.user.exception.InvalidPaginationException;
import com.bankati.user.security.AuthenticatedUser;
import com.bankati.user.security.CurrentUserProvider;
import com.bankati.user.service.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Exemple de référence pour les équipes : contrôleur mince, validation des DTO,
 * contrôle du rôle en entrée, logique métier dans le service.
 *
 * Les routes protégées exigent un JWT vérifié par Spring Security.
 */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Utilisateurs")
@SecurityRequirement(name = "BearerAuth")
public class UserController {

    private final UserService userService;
    private final CurrentUserProvider currentUserProvider;

    public UserController(UserService userService, CurrentUserProvider currentUserProvider) {
        this.userService = userService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    @Operation(summary = "Créer un utilisateur (mot de passe provisoire généré par le serveur)")
    public ResponseEntity<CreatedUserResponse> create(
            @Valid @RequestBody CreateUserRequest request) {
        AuthenticatedUser caller = currentUserProvider.resolve();
        caller.requireAnyRole(Role.ADMIN, Role.AGENT);

        CreatedUserResponse created = userService.createUser(request, caller);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.user().id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Lister les utilisateurs (paginé)")
    public Page<UserResponse> list(
            @RequestParam(defaultValue = "0") @Parameter(description = "Numéro de page, à partir de zéro", example = "0")
            int page,
            @RequestParam(defaultValue = "20") @Parameter(description = "Nombre de résultats (1 à 100)", example = "20")
            int size,
            @RequestParam(defaultValue = "createdAt,desc")
            @Parameter(description = "Tri: propriété autorisée et direction asc/desc", example = "createdAt,desc")
            String sort) {
        currentUserProvider.resolve().requireAnyRole(Role.ADMIN);
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidPaginationException("page doit être >= 0 et size doit être compris entre 1 et 100");
        }
        return userService.findAll(PageRequest.of(page, size, parseSort(sort)));
    }

    private Sort parseSort(String value) {
        String[] parts = value.split(",", -1);
        if (parts.length != 2 || parts[0].isBlank()) {
            throw new InvalidPaginationException("sort doit avoir le format propriété,asc ou propriété,desc");
        }
        String property = parts[0].trim();
        if (!java.util.Set.of("createdAt", "phoneNumber", "firstName", "lastName", "role", "status")
                .contains(property)) {
            throw new InvalidPaginationException("Propriété de tri non autorisée");
        }
        try {
            return Sort.by(Sort.Direction.fromString(parts[1].trim()), property);
        } catch (IllegalArgumentException exception) {
            throw new InvalidPaginationException("La direction de tri doit être asc ou desc");
        }
    }

    @GetMapping("/me")
    @Operation(summary = "Consulter son propre profil")
    public UserResponse me() {
        return userService.findById(currentUserProvider.resolve().id());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un utilisateur")
    public UserResponse findById(
            @PathVariable UUID id) {
        currentUserProvider.resolve().requireAnyRole(Role.ADMIN, Role.AGENT);
        return userService.findById(id);
    }

    @PatchMapping("/{id}/block")
    @Operation(summary = "Bloquer un utilisateur")
    public UserResponse block(
            @PathVariable UUID id) {
        AuthenticatedUser caller = currentUserProvider.resolve();
        caller.requireAnyRole(Role.ADMIN);
        return userService.block(id, caller);
    }

    @PatchMapping("/{id}/unblock")
    @Operation(summary = "Débloquer un utilisateur")
    public UserResponse unblock(
            @PathVariable UUID id) {
        AuthenticatedUser caller = currentUserProvider.resolve();
        caller.requireAnyRole(Role.ADMIN);
        return userService.unblock(id, caller);
    }
}
