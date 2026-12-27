-- 008: recruitment rounds
--
-- Run once, BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/008_recruitment_rounds.sql
--
-- It adds two empty tables and one new, empty column to interviews. No saved value changes.
-- Jobs without rounds, and all existing applications and interviews, work as before.
-- Everything is in one transaction, so if any step fails nothing changes.

BEGIN;

-- The steps of one job's recruitment process, in order.
CREATE TABLE recruitment_rounds (
    id              BIGINT GENERATED ALWAYS AS IDENTITY,
    job_id          BIGINT       NOT NULL,
    -- 1, 2, 3 ... within the job.
    sequence_number INTEGER      NOT NULL,
    type            VARCHAR(30)  NOT NULL,
    name            VARCHAR(100) NOT NULL,
    mandatory       BOOLEAN      NOT NULL,
    instructions    TEXT,
    -- Local time in India, like the other timestamps. Empty until the company decides it.
    scheduled_at    TIMESTAMP,
    mode            VARCHAR(20),
    venue           VARCHAR(255),
    meeting_link    VARCHAR(500),
    status          VARCHAR(20)  NOT NULL,
    opened_at       TIMESTAMP,
    published_at    TIMESTAMP,

    CONSTRAINT recruitment_rounds_pkey PRIMARY KEY (id),
    CONSTRAINT fk_round_job FOREIGN KEY (job_id) REFERENCES jobs(id) ON DELETE CASCADE,
    -- Checked at the commit, because changing the order gives two rounds the same number for a moment.
    CONSTRAINT unique_round_sequence UNIQUE (job_id, sequence_number) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT chk_round_sequence CHECK (sequence_number > 0),
    CONSTRAINT chk_round_status CHECK (status IN ('PLANNED', 'OPEN', 'PUBLISHED', 'SKIPPED')),
    CONSTRAINT chk_round_times CHECK (
        (opened_at IS NOT NULL) = (status IN ('OPEN', 'PUBLISHED'))
        AND (published_at IS NOT NULL) = (status = 'PUBLISHED')
    ),
    -- A mandatory round can never be passed over.
    CONSTRAINT chk_round_skipped CHECK (status <> 'SKIPPED' OR NOT mandatory)
);

CREATE UNIQUE INDEX unique_round_name ON recruitment_rounds (job_id, lower(name));

-- At most one round of a job is open.
CREATE UNIQUE INDEX unique_open_round ON recruitment_rounds (job_id) WHERE status = 'OPEN';

-- One row for each candidate who takes part in a round.
CREATE TABLE round_results (
    id             BIGINT GENERATED ALWAYS AS IDENTITY,
    round_id       BIGINT      NOT NULL,
    application_id BIGINT      NOT NULL,
    status         VARCHAR(20) NOT NULL,
    -- Internal to the company, like the feedback of an interview.
    feedback       TEXT,
    -- Increases with every change, so an old page cannot overwrite a newer result.
    version        INTEGER     NOT NULL,

    CONSTRAINT round_results_pkey PRIMARY KEY (id),
    CONSTRAINT fk_result_round FOREIGN KEY (round_id) REFERENCES recruitment_rounds(id) ON DELETE CASCADE,
    CONSTRAINT fk_result_application FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE,
    CONSTRAINT unique_round_candidate UNIQUE (round_id, application_id),
    CONSTRAINT chk_result_status CHECK (status IN ('PENDING', 'PRESENT', 'PASSED', 'FAILED', 'ABSENT'))
);

CREATE INDEX idx_result_application ON round_results (application_id);

-- The round that an interview belongs to. Empty for jobs without rounds.
ALTER TABLE interviews ADD COLUMN round_id BIGINT;

-- Two columns, so the student of the interview always takes part in that round.
ALTER TABLE interviews ADD CONSTRAINT fk_interview_round
    FOREIGN KEY (round_id, application_id) REFERENCES round_results (round_id, application_id);

CREATE INDEX idx_interview_round ON interviews (round_id, application_id) WHERE round_id IS NOT NULL;

COMMIT;


-- To undo (this forgets every round and round result; interviews are kept):
--   BEGIN;
--   ALTER TABLE interviews DROP COLUMN round_id;
--   DROP TABLE round_results;
--   DROP TABLE recruitment_rounds;
--   COMMIT;
