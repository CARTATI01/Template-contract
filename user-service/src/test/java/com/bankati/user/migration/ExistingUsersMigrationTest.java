package com.bankati.user.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

class ExistingUsersMigrationTest {

    @Test
    void upgrades_an_existing_users_table_without_losing_existing_rows() throws Exception {
        String databaseUrl = "jdbc:h2:mem:existing_users_migration;MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
        UUID userId = UUID.randomUUID();
        UUID completedChallengeId = UUID.randomUUID();
        try (var connection = DriverManager.getConnection(databaseUrl, "sa", "");
             var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE users (
                        id UUID PRIMARY KEY,
                        phone_number VARCHAR(10) NOT NULL UNIQUE,
                        first_name VARCHAR(100) NOT NULL,
                        last_name VARCHAR(100) NOT NULL,
                        email VARCHAR(150),
                        national_id VARCHAR(20) NOT NULL UNIQUE,
                        role VARCHAR(20) NOT NULL,
                        status VARCHAR(20) NOT NULL,
                        password_hash VARCHAR(100) NOT NULL,
                        must_change_password BOOLEAN NOT NULL,
                        failed_authentication_attempts INTEGER NOT NULL DEFAULT 0,
                        temporarily_blocked_until TIMESTAMP WITH TIME ZONE,
                        auth_token_version INTEGER NOT NULL DEFAULT 0,
                        email_otp_verified BOOLEAN NOT NULL DEFAULT FALSE,
                        created_at TIMESTAMP WITH TIME ZONE NOT NULL,
                        created_by UUID,
                        version BIGINT NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    CREATE TABLE login_challenges (
                        id UUID PRIMARY KEY,
                        user_id UUID NOT NULL,
                        code_digest VARCHAR(64) NOT NULL,
                        created_at TIMESTAMP WITH TIME ZONE NOT NULL,
                        expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
                        last_sent_at TIMESTAMP WITH TIME ZONE NOT NULL,
                        attempts INTEGER NOT NULL DEFAULT 0,
                        resends INTEGER NOT NULL DEFAULT 0,
                        completed_at TIMESTAMP WITH TIME ZONE,
                        version BIGINT NOT NULL DEFAULT 0
                    )
                    """);
            try (var insert = connection.prepareStatement("""
                    INSERT INTO users
                        (id, phone_number, first_name, last_name, email, national_id, role, status,
                         password_hash, must_change_password, failed_authentication_attempts,
                         temporarily_blocked_until, auth_token_version, email_otp_verified, created_at, version)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 4, ?, 0, TRUE, CURRENT_TIMESTAMP, 0)
                    """)) {
                insert.setObject(1, userId);
                insert.setString(2, "0612345678");
                insert.setString(3, "Legacy");
                insert.setString(4, "User");
                insert.setString(5, "legacy@example.test");
                insert.setString(6, "LEGACY-1");
                insert.setString(7, "CLIENT");
                insert.setString(8, "ACTIVE");
                insert.setString(9, "preserved-password-hash");
                insert.setBoolean(10, false);
                insert.setTimestamp(11, java.sql.Timestamp.from(java.time.Instant.now().plusSeconds(600)));
                insert.executeUpdate();
            }
            try (var insertChallenge = connection.prepareStatement("""
                    INSERT INTO login_challenges
                        (id, user_id, code_digest, created_at, expires_at, last_sent_at, completed_at, version)
                    VALUES (?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)
                    """)) {
                insertChallenge.setObject(1, completedChallengeId);
                insertChallenge.setObject(2, userId);
                insertChallenge.setString(3, "previously-completed-otp-digest");
                insertChallenge.executeUpdate();
            }
        }

        Flyway.configure()
                .dataSource(databaseUrl, "sa", "")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .locations("classpath:db/migration")
                .load()
                .migrate();

        try (var connection = DriverManager.getConnection(databaseUrl, "sa", "");
             var query = connection.prepareStatement("""
                     SELECT phone_number, email, password_hash, failed_login_attempts, locked_until
                     FROM users WHERE id = ?
                     """)) {
            query.setObject(1, userId);
            try (ResultSet result = query.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getString("phone_number")).isEqualTo("0612345678");
                assertThat(result.getString("email")).isEqualTo("legacy@example.test");
                assertThat(result.getString("password_hash")).isEqualTo("preserved-password-hash");
                assertThat(result.getInt("failed_login_attempts")).isEqualTo(4);
                assertThat(result.getTimestamp("locked_until")).isNotNull();
            }
        }

        try (var connection = DriverManager.getConnection(databaseUrl, "sa", "");
             var query = connection.createStatement().executeQuery("""
                     SELECT count(*) FROM information_schema.tables
                     WHERE table_schema = 'PUBLIC'
                       AND table_name IN ('LOGIN_CHALLENGES', 'REFRESH_TOKENS', 'OTP_SEND_EVENTS')
                     """)) {
            assertThat(query.next()).isTrue();
            assertThat(query.getInt(1)).isZero();
        }
        try (var connection = DriverManager.getConnection(databaseUrl, "sa", "");
             var query = connection.createStatement().executeQuery("""
                     SELECT count(*) FROM information_schema.columns
                     WHERE table_schema = 'PUBLIC'
                       AND table_name = 'USERS'
                       AND column_name IN (
                           'FAILED_LOGIN_ATTEMPTS', 'LOCKED_UNTIL',
                           'FAILED_AUTHENTICATION_ATTEMPTS', 'TEMPORARILY_BLOCKED_UNTIL',
                           'EMAIL_OTP_VERIFIED', 'AUTH_TOKEN_VERSION'
                       )
                     """)) {
            assertThat(query.next()).isTrue();
            assertThat(query.getInt(1)).isEqualTo(2);
        }
    }
}
