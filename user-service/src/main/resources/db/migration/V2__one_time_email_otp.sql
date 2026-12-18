ALTER TABLE users
    ADD COLUMN IF NOT EXISTS email_otp_verified BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE users
SET email_otp_verified = TRUE
WHERE EXISTS (
    SELECT 1
    FROM login_challenges
    WHERE login_challenges.user_id = users.id
      AND login_challenges.completed_at IS NOT NULL
);
