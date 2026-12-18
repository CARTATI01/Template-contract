package com.bankati.user.repository;

import java.util.Optional;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bankati.user.domain.Role;
import com.bankati.user.domain.User;

import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByPhoneNumber(String phoneNumber);

    boolean existsByPhoneNumber(String phoneNumber);

    boolean existsByNationalId(String nationalId);

    boolean existsByRole(Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :userId")
    Optional<User> findByIdForUpdate(@Param("userId") UUID userId);

    @Modifying(clearAutomatically = true)
    @Query(value = """
            update users
               set failed_login_attempts = failed_login_attempts + 1,
                   status = case
                       when failed_login_attempts + 1 >= :maxAttempts
                           and status in ('PENDING_ACTIVATION', 'TEMPORARILY_BLOCKED_PENDING_ACTIVATION')
                           then 'TEMPORARILY_BLOCKED_PENDING_ACTIVATION'
                       when failed_login_attempts + 1 >= :maxAttempts then 'TEMPORARILY_BLOCKED'
                       when status = 'TEMPORARILY_BLOCKED_PENDING_ACTIVATION'
                           and locked_until <= :now then 'PENDING_ACTIVATION'
                       when status = 'TEMPORARILY_BLOCKED' and locked_until <= :now then 'ACTIVE'
                       else status
                   end,
                   locked_until = case
                       when failed_login_attempts + 1 >= :maxAttempts
                           then cast(:blockedUntil as timestamp with time zone)
                       else cast(null as timestamp with time zone)
                   end,
                   version = version + 1
             where id = :userId
               and (
                   status = 'ACTIVE'
                   or status = 'PENDING_ACTIVATION'
                   or (status = 'TEMPORARILY_BLOCKED'
                       and (locked_until is null or locked_until <= :now))
                   or (status = 'TEMPORARILY_BLOCKED_PENDING_ACTIVATION'
                       and (locked_until is null or locked_until <= :now))
               )
            """, nativeQuery = true)
    int recordFailedLoginAttempt(
            @Param("userId") UUID userId,
            @Param("maxAttempts") int maxAttempts,
            @Param("blockedUntil") Instant blockedUntil,
            @Param("now") Instant now);
}
