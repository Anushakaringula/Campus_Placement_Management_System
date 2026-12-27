-- V2: students confirm their email address before an account exists.
--
-- It only adds one new, empty table. No existing table or row changes, and accounts that already exist
-- keep working. An address in this table does not reserve anything: it blocks neither an import nor
-- another registration, so nobody can occupy the address of a classmate.
--
-- To undo it (open registration links stop working): DROP TABLE public.pending_registrations;

CREATE TABLE public.pending_registrations (
    id         BIGINT GENERATED ALWAYS AS IDENTITY,
    name       VARCHAR(100) NOT NULL,
    email      VARCHAR(150) NOT NULL,
    -- SHA-256 of the token in hex. The token itself exists only in the email.
    token_hash VARCHAR(64)  NOT NULL,
    expires_at TIMESTAMPTZ  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pending_registrations_pkey PRIMARY KEY (id),

    -- Registering again replaces the row, so only the newest link works.
    CONSTRAINT unique_pending_email UNIQUE (email),
    CONSTRAINT unique_pending_token UNIQUE (token_hash),
    CONSTRAINT chk_pending_token CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_pending_expiry CHECK (expires_at > created_at)
);
