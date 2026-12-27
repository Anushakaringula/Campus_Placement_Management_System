-- 010: job offers
--
-- Run once, AFTER 009 and BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/010_offers.sql
--
-- It adds one empty table. Nobody gets an offer automatically: companies release them for applicants
-- who are already selected. It also lets the audit log record actions that nobody performed, such as
-- an offer that expired. No existing row changes.
-- Everything is in one transaction, so if any step fails nothing changes.

BEGIN;

CREATE TABLE offers (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY,
    application_id          BIGINT         NOT NULL,

    -- The terms. They are copied from the form and never change, even if the job is edited later.
    job_title               VARCHAR(150)   NOT NULL,
    annual_compensation     NUMERIC(10, 2) NOT NULL,
    employment_type         VARCHAR(30)    NOT NULL,
    work_location           VARCHAR(150)   NOT NULL,
    joining_date            DATE           NOT NULL,
    -- The offer can be accepted BEFORE this moment. Local time in India, like the other timestamps.
    acceptance_deadline     TIMESTAMP      NOT NULL,
    additional_instructions VARCHAR(2000),

    status                  VARCHAR(20)    NOT NULL,
    released_at             TIMESTAMP      NOT NULL,
    -- When it was accepted, declined or revoked, or when it expired.
    closed_at               TIMESTAMP,
    -- Of the student who declined (optional), or of the company that revoked (mandatory).
    reason                  VARCHAR(500),

    CONSTRAINT offers_pkey PRIMARY KEY (id),
    CONSTRAINT fk_offer_application FOREIGN KEY (application_id) REFERENCES applications (id),
    CONSTRAINT chk_offer_status CHECK (status IN ('RELEASED', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'REVOKED')),
    CONSTRAINT chk_offer_type CHECK (employment_type IN ('FULL_TIME', 'INTERNSHIP', 'INTERNSHIP_THEN_FULL_TIME', 'CONTRACT')),
    CONSTRAINT chk_offer_compensation CHECK (annual_compensation > 0),
    CONSTRAINT chk_offer_dates CHECK (
        acceptance_deadline > released_at AND joining_date >= acceptance_deadline::date
    ),
    CONSTRAINT chk_offer_closed CHECK ((closed_at IS NULL) = (status = 'RELEASED')),
    CONSTRAINT chk_offer_accepted_in_time CHECK (status <> 'ACCEPTED' OR closed_at < acceptance_deadline),
    CONSTRAINT chk_offer_reason CHECK (
        (reason IS NULL OR status IN ('DECLINED', 'REVOKED')) AND (status <> 'REVOKED' OR reason IS NOT NULL)
    )
);

-- One offer that is waiting or accepted for each application. Declined, expired and revoked ones are history.
CREATE UNIQUE INDEX unique_active_offer ON offers (application_id) WHERE status IN ('RELEASED', 'ACCEPTED');

-- The history of one application, and the offers whose deadline has passed.
CREATE INDEX idx_offer_application ON offers (application_id, id);
CREATE INDEX idx_offer_deadline ON offers (acceptance_deadline) WHERE status = 'RELEASED';

-- Audit log: no actor and no role together mean that the system did it.
ALTER TABLE audit_logs ALTER COLUMN actor_id DROP NOT NULL, ALTER COLUMN actor_role DROP NOT NULL;
ALTER TABLE audit_logs ADD CONSTRAINT chk_audit_actor CHECK ((actor_id IS NULL) = (actor_role IS NULL));

COMMIT;

-- To undo (this deletes every offer).
-- If the audit log already has a record of the system, it stops with an error and changes nothing,
-- because audit records are never deleted:
--   BEGIN;
--   ALTER TABLE audit_logs DROP CONSTRAINT chk_audit_actor;
--   ALTER TABLE audit_logs ALTER COLUMN actor_id SET NOT NULL, ALTER COLUMN actor_role SET NOT NULL;
--   DROP TABLE offers;
--   COMMIT;
