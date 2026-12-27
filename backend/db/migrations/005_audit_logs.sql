-- 005: audit log
--
-- Run once, BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/005_audit_logs.sql
--
-- It adds one table, its indexes and a trigger. No existing table or row changes.
-- Everything is in one transaction, so if any step fails nothing changes.
-- The log starts empty: earlier actions were not recorded, and none are invented.

BEGIN;

CREATE TABLE audit_logs (
    id             BIGINT GENERATED ALWAYS AS IDENTITY,
    -- Local time in India, like the other timestamps.
    occurred_at    TIMESTAMP    NOT NULL,

    -- Who did it, as they were at that moment. Deliberately no foreign key to users, and none to
    -- the resource: the history must stay readable and must never depend on other rows.
    actor_id       BIGINT       NOT NULL,
    actor_name     VARCHAR(100) NOT NULL,
    actor_role     VARCHAR(20)  NOT NULL,

    -- No CHECK on these two, so a new module only adds a Java enum value, not a migration.
    action         VARCHAR(50)  NOT NULL,
    resource_type  VARCHAR(30)  NOT NULL,
    resource_id    BIGINT       NOT NULL,
    resource_label VARCHAR(255) NOT NULL,

    -- Only the fields that the action changed. previous_state is NULL when something was created.
    previous_state JSONB,
    new_state      JSONB        NOT NULL,

    CONSTRAINT audit_logs_pkey PRIMARY KEY (id),
    CONSTRAINT chk_audit_role CHECK (actor_role IN ('STUDENT', 'COMPANY', 'TPO')),
    CONSTRAINT chk_audit_states CHECK (
        jsonb_typeof(new_state) = 'object'
        AND (previous_state IS NULL OR jsonb_typeof(previous_state) = 'object')
    )
);

-- The list in time order, one kind of action in time order, and the history of one record.
CREATE INDEX idx_audit_time ON audit_logs (occurred_at, id);
CREATE INDEX idx_audit_action ON audit_logs (action, occurred_at, id);
CREATE INDEX idx_audit_resource ON audit_logs (resource_type, resource_id, occurred_at, id);

-- Append-only: rows can be added and read, but not changed or removed.
CREATE FUNCTION refuse_audit_change() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only: % is not allowed', TG_OP
        USING ERRCODE = 'restrict_violation';
END;
$$;

-- FOR EACH STATEMENT also covers TRUNCATE, and statements that match no row.
CREATE TRIGGER audit_logs_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_audit_change();

COMMIT;

-- Check the result:
--   \d audit_logs
--
-- To undo it. This deletes the whole audit history:
--   BEGIN;
--   DROP TABLE audit_logs;
--   DROP FUNCTION refuse_audit_change();
--   COMMIT;
