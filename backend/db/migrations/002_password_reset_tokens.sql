-- 002: password reset tokens
--
-- Run once, BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/002_password_reset_tokens.sql
--
-- It only adds one new, empty table. No existing table or row changes.
-- Everything is in one transaction, so if any step fails nothing changes.

BEGIN;

CREATE TABLE password_reset_tokens (
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    user_id    BIGINT      NOT NULL,
    -- SHA-256 of the token in hex. The token itself exists only in the email.
    token_hash VARCHAR(64) NOT NULL,
    -- With time zone, so the expiry is one exact moment whatever zone the server uses.
    expires_at TIMESTAMPTZ NOT NULL,
    -- NULL until the token has been used to change the password.
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT password_reset_tokens_pkey PRIMARY KEY (id),

    -- Also creates the index used to look a token up.
    CONSTRAINT unique_reset_token_hash UNIQUE (token_hash),

    -- Tokens are meaningless without their user.
    CONSTRAINT fk_reset_token_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,

    -- Rejects anything that is not a SHA-256 hash, such as a raw token stored by mistake.
    CONSTRAINT chk_reset_token_hash CHECK (token_hash ~ '^[0-9a-f]{64}$'),

    CONSTRAINT chk_reset_token_expiry CHECK (expires_at > created_at)
);

-- At most one unused token per user. It also makes finding that token fast.
CREATE UNIQUE INDEX unique_unused_reset_token
    ON password_reset_tokens (user_id)
    WHERE used_at IS NULL;

COMMIT;

-- Check the result:
--   \d password_reset_tokens
--
-- To undo it (outstanding reset links stop working; accounts are not affected):
--   DROP TABLE password_reset_tokens;
