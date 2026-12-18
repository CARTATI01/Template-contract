package com.bankati.user.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Utilisateur de la banque.
 *
 * Règles portées par l'entité elle-même (et non par le service) :
 * un utilisateur est toujours créé ACTIF avec un mot de passe provisoire
 * qu'il devra changer à sa première connexion.
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Le login est le numéro de téléphone. */
    @Column(name = "phone_number", nullable = false, unique = true, length = 10)
    private String phoneNumber;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    /** Facultatif. */
    @Column(length = 150)
    private String email;

    /** Numéro de CIN. */
    @Column(name = "national_id", nullable = false, unique = true, length = 20)
    private String nationalId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    @Column(name = "failed_login_attempts", nullable = false, columnDefinition = "integer default 0")
    private int failedLoginAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Identifiant de l'utilisateur qui a fait la création (null pour l'administrateur initial). */
    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    /** Verrouillage optimiste : empêche deux modifications simultanées de s'écraser. */
    @Version
    private Long version;

    protected User() {
        // requis par JPA
    }

    public static User create(String phoneNumber, String firstName, String lastName, String email,
                              String nationalId, Role role, String passwordHash, UUID createdBy) {
        User user = new User();
        user.phoneNumber = phoneNumber;
        user.firstName = firstName;
        user.lastName = lastName;
        user.email = email;
        user.nationalId = nationalId;
        user.role = role;
        user.passwordHash = passwordHash;
        user.createdBy = createdBy;
        user.status = UserStatus.PENDING_ACTIVATION;
        user.mustChangePassword = true;
        user.failedLoginAttempts = 0;
        user.createdAt = Instant.now();
        return user;
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.mustChangePassword = false;
    }

    public void block() {
        this.status = status == UserStatus.PENDING_ACTIVATION
                || status == UserStatus.TEMPORARILY_BLOCKED_PENDING_ACTIVATION
                ? UserStatus.BLOCKED_PENDING_ACTIVATION
                : UserStatus.BLOCKED;
        this.lockedUntil = null;
    }

    public void unblock() {
        this.status = status == UserStatus.BLOCKED_PENDING_ACTIVATION
                || status == UserStatus.TEMPORARILY_BLOCKED_PENDING_ACTIVATION
                ? UserStatus.PENDING_ACTIVATION
                : UserStatus.ACTIVE;
        this.lockedUntil = null;
    }

    public void activate() {
        this.status = UserStatus.ACTIVE;
        this.lockedUntil = null;
        resetFailedLoginAttempts();
    }

    public void resetFailedLoginAttempts() {
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        if (status == UserStatus.TEMPORARILY_BLOCKED) {
            this.status = UserStatus.ACTIVE;
        } else if (status == UserStatus.TEMPORARILY_BLOCKED_PENDING_ACTIVATION) {
            this.status = UserStatus.PENDING_ACTIVATION;
        }
    }

    public boolean isBlocked() {
        return isBlockedAt(Instant.now());
    }

    public boolean isBlockedAt(Instant instant) {
        return status == UserStatus.BLOCKED
                || status == UserStatus.BLOCKED_PENDING_ACTIVATION
                || (status == UserStatus.TEMPORARILY_BLOCKED
                    || status == UserStatus.TEMPORARILY_BLOCKED_PENDING_ACTIVATION)
                && (lockedUntil == null || lockedUntil.isAfter(instant));
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public UUID getId() {
        return id;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getEmail() {
        return email;
    }

    public String getNationalId() {
        return nationalId;
    }

    public Role getRole() {
        return role;
    }

    public UserStatus getStatus() {
        if (status == UserStatus.TEMPORARILY_BLOCKED
                && lockedUntil != null
                && !lockedUntil.isAfter(Instant.now())) {
            return UserStatus.ACTIVE;
        }
        if (status == UserStatus.TEMPORARILY_BLOCKED_PENDING_ACTIVATION
                && lockedUntil != null
                && !lockedUntil.isAfter(Instant.now())) {
            return UserStatus.PENDING_ACTIVATION;
        }
        return status;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }
}
