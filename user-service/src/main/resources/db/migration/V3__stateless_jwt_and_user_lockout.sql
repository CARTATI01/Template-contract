ALTER TABLE users ADD COLUMN IF NOT EXISTS failed_login_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN IF NOT EXISTS locked_until TIMESTAMP WITH TIME ZONE;

UPDATE users
SET failed_login_attempts = COALESCE(failed_authentication_attempts, 0),
    locked_until = temporarily_blocked_until;

UPDATE users
SET status = 'ACTIVE'
WHERE status = 'TEMPORARILY_BLOCKED'
  AND (locked_until IS NULL OR locked_until <= CURRENT_TIMESTAMP);

DROP TABLE IF EXISTS login_challenges;
DROP TABLE IF EXISTS otp_send_events;
DROP TABLE IF EXISTS refresh_tokens;

ALTER TABLE users DROP COLUMN IF EXISTS failed_authentication_attempts;
ALTER TABLE users DROP COLUMN IF EXISTS temporarily_blocked_until;
ALTER TABLE users DROP COLUMN IF EXISTS email_otp_verified;
ALTER TABLE users DROP COLUMN IF EXISTS auth_token_version;
