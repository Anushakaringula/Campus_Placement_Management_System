-- 009: cancelling rounds and correcting published results
--
-- Run once, AFTER 008 and BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/009_round_corrections.sql
--
-- It adds columns to recruitment_rounds and round_results, and one empty table.
-- No round, result, application or interview changes. Only the new column ended_application is filled in.
-- Everything is in one transaction, so if any step fails nothing changes.

BEGIN;

ALTER TABLE recruitment_rounds
    ADD COLUMN cancelled_at      TIMESTAMP,
    -- Written by the company. The candidates read it.
    ADD COLUMN cancel_reason     VARCHAR(500),
    -- The cancelled round that this one repeats.
    ADD COLUMN replaces_round_id BIGINT;

ALTER TABLE recruitment_rounds ADD CONSTRAINT fk_round_replaces
    FOREIGN KEY (replaces_round_id) REFERENCES recruitment_rounds (id);
-- A round is replaced at most once. The replacement can be cancelled and replaced again.
ALTER TABLE recruitment_rounds ADD CONSTRAINT unique_round_replacement UNIQUE (replaces_round_id);

ALTER TABLE recruitment_rounds DROP CONSTRAINT chk_round_status;
ALTER TABLE recruitment_rounds ADD CONSTRAINT chk_round_status
    CHECK (status IN ('PLANNED', 'OPEN', 'PUBLISHED', 'SKIPPED', 'CANCELLED'));

ALTER TABLE recruitment_rounds DROP CONSTRAINT chk_round_times;
ALTER TABLE recruitment_rounds ADD CONSTRAINT chk_round_times CHECK (
    (opened_at IS NOT NULL) = (status IN ('OPEN', 'PUBLISHED', 'CANCELLED'))
    AND (published_at IS NOT NULL) = (status = 'PUBLISHED')
    AND (cancelled_at IS NOT NULL) = (status = 'CANCELLED')
    AND (cancel_reason IS NOT NULL) = (status = 'CANCELLED')
);

-- A replacement has the same name as the cancelled round.
DROP INDEX unique_round_name;
CREATE UNIQUE INDEX unique_round_name ON recruitment_rounds (job_id, lower(name)) WHERE status <> 'CANCELLED';

-- True if publishing or correcting this result ended the application. Only such an application can be reopened.
ALTER TABLE round_results ADD COLUMN ended_application BOOLEAN NOT NULL DEFAULT FALSE;

-- For rounds that were already published. The audit log knows which applications ended because of them.
UPDATE round_results x SET ended_application = TRUE
FROM recruitment_rounds r, applications a
WHERE r.id = x.round_id AND a.id = x.application_id
  AND r.status = 'PUBLISHED' AND r.mandatory
  AND x.status IN ('FAILED', 'ABSENT') AND a.status = 'REJECTED'
  AND EXISTS (
      SELECT 1 FROM audit_logs l
      WHERE l.resource_type = 'APPLICATION' AND l.resource_id = a.id AND l.action = 'APPLICATION_REJECTED'
        AND l.new_state ->> 'reason' = 'The results of ' || r.name || ' were published'
  );

-- What a published result was before. Rows are only added, never changed.
CREATE TABLE result_corrections (
    id              BIGINT GENERATED ALWAYS AS IDENTITY,
    result_id       BIGINT       NOT NULL,
    previous_status VARCHAR(20)  NOT NULL,
    new_status      VARCHAR(20)  NOT NULL,
    -- Internal to the company and the TPO.
    reason          VARCHAR(500) NOT NULL,
    corrected_at    TIMESTAMP    NOT NULL,

    CONSTRAINT result_corrections_pkey PRIMARY KEY (id),
    CONSTRAINT fk_correction_result FOREIGN KEY (result_id) REFERENCES round_results (id) ON DELETE CASCADE,
    CONSTRAINT chk_correction_status CHECK (
        previous_status IN ('PASSED', 'FAILED', 'ABSENT')
        AND new_status IN ('PASSED', 'FAILED', 'ABSENT')
        AND previous_status <> new_status
    )
);

CREATE INDEX idx_correction_result ON result_corrections (result_id);

COMMIT;


-- To undo (this forgets the history of corrections; corrected results stay as they are).
-- If a round was already cancelled it stops with an error and changes nothing, because 008 has no such status:
--   BEGIN;
--   DROP TABLE result_corrections;
--   ALTER TABLE round_results DROP COLUMN ended_application;
--   DROP INDEX unique_round_name;
--   CREATE UNIQUE INDEX unique_round_name ON recruitment_rounds (job_id, lower(name));
--   ALTER TABLE recruitment_rounds DROP CONSTRAINT chk_round_times, DROP CONSTRAINT chk_round_status;
--   ALTER TABLE recruitment_rounds ADD CONSTRAINT chk_round_status
--       CHECK (status IN ('PLANNED', 'OPEN', 'PUBLISHED', 'SKIPPED'));
--   ALTER TABLE recruitment_rounds ADD CONSTRAINT chk_round_times CHECK (
--       (opened_at IS NOT NULL) = (status IN ('OPEN', 'PUBLISHED'))
--       AND (published_at IS NOT NULL) = (status = 'PUBLISHED')
--   );
--   ALTER TABLE recruitment_rounds DROP COLUMN cancelled_at, DROP COLUMN cancel_reason, DROP COLUMN replaces_round_id;
--   COMMIT;
