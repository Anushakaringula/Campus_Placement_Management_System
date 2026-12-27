-- 011: configurable placement policy
--
-- Run once, AFTER 010 and BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/011_placement_policies.sql
--
-- It adds two tables and one row. The row holds the rules that the system already had: a selected
-- student cannot apply again, only verified students can apply, and every batch takes part.
-- So nothing changes until the TPO changes the policy. No existing row changes.
-- Everything is in one transaction, so if any step fails nothing changes.

BEGIN;

CREATE TABLE placement_policies (
    -- There is exactly one policy. Its history is in audit_logs.
    id                      BIGINT        NOT NULL,

    -- When a student counts as placed: SELECTION or OFFER_ACCEPTANCE.
    placement_starts_at     VARCHAR(20)   NOT NULL,
    -- What a placed student can still apply for.
    placed_students         VARCHAR(20)   NOT NULL,
    -- NULL: no limit.
    maximum_accepted_offers INTEGER,
    -- A dream job meets both conditions, or the one that is set. In INR per year, and in percent.
    dream_minimum_salary    NUMERIC(10, 2),
    dream_minimum_increase  NUMERIC(6, 2),
    verification_required   BOOLEAN       NOT NULL,

    -- An old page cannot overwrite a newer policy.
    version                 BIGINT        NOT NULL,
    -- NULL: never changed since the migration.
    updated_at              TIMESTAMP,
    updated_by              BIGINT,

    CONSTRAINT placement_policies_pkey PRIMARY KEY (id),
    CONSTRAINT fk_policy_editor FOREIGN KEY (updated_by) REFERENCES users (id),
    CONSTRAINT chk_policy_single CHECK (id = 1),
    CONSTRAINT chk_policy_start CHECK (placement_starts_at IN ('SELECTION', 'OFFER_ACCEPTANCE')),
    CONSTRAINT chk_policy_placed CHECK (placed_students IN ('NO_JOBS', 'DREAM_JOBS', 'ANY_JOB')),
    CONSTRAINT chk_policy_maximum CHECK (maximum_accepted_offers BETWEEN 1 AND 20),
    -- A condition that is NULL is not checked by the first constraint.
    CONSTRAINT chk_policy_positive CHECK (dream_minimum_salary > 0 AND dream_minimum_increase > 0),
    CONSTRAINT chk_policy_dream CHECK (
        (placed_students = 'DREAM_JOBS') =
            (dream_minimum_salary IS NOT NULL OR dream_minimum_increase IS NOT NULL)
    ),
    -- An increase needs an accepted package to compare with.
    CONSTRAINT chk_policy_increase CHECK (
        dream_minimum_increase IS NULL OR placement_starts_at = 'OFFER_ACCEPTANCE'
    ),
    -- Otherwise placed students could apply, but never accept anything.
    CONSTRAINT chk_policy_reachable CHECK (
        maximum_accepted_offers IS NULL OR maximum_accepted_offers > 1
        OR placement_starts_at = 'SELECTION' OR placed_students = 'NO_JOBS'
    ),
    CONSTRAINT chk_policy_updated CHECK ((updated_at IS NULL) = (updated_by IS NULL))
);

-- The batches that take part. No row means every batch.
CREATE TABLE placement_policy_years (
    policy_id       BIGINT  NOT NULL,
    graduation_year INTEGER NOT NULL,

    CONSTRAINT placement_policy_years_pkey PRIMARY KEY (policy_id, graduation_year),
    CONSTRAINT fk_policy_year FOREIGN KEY (policy_id) REFERENCES placement_policies (id),
    CONSTRAINT chk_policy_year CHECK (graduation_year BETWEEN 2000 AND 2100)
);

INSERT INTO placement_policies (id, placement_starts_at, placed_students, verification_required, version)
VALUES (1, 'SELECTION', 'NO_JOBS', TRUE, 0);

COMMIT;

-- To undo (the previous backend version always uses the rules of the first row):
--   BEGIN;
--   DROP TABLE placement_policy_years;
--   DROP TABLE placement_policies;
--   COMMIT;
-- Records in the audit log and notifications about the policy stay. The previous backend version
-- does not know their type, so remove the notifications too:
--   DELETE FROM notification_emails WHERE notification_id IN (SELECT id FROM notifications WHERE type = 'POLICY_CHANGED');
--   DELETE FROM notifications WHERE type = 'POLICY_CHANGED';
