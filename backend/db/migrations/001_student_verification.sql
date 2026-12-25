-- 001: student academic verification
--
-- Run once, BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/001_student_verification.sql
--
-- It only adds columns. Existing rows are kept and become PENDING.
-- Everything is in one transaction, so if any step fails nothing changes.

BEGIN;

ALTER TABLE students
    -- NOT NULL with a DEFAULT also fills in every existing row.
    ADD COLUMN verification_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN reviewed_at         TIMESTAMP,
    ADD COLUMN reviewed_by         BIGINT,
    ADD COLUMN rejection_reason    VARCHAR(500);

-- The reviewer must be a real user.
ALTER TABLE students
    ADD CONSTRAINT fk_student_reviewer
        FOREIGN KEY (reviewed_by) REFERENCES users(id);

-- Only the three known statuses.
ALTER TABLE students
    ADD CONSTRAINT chk_student_verification_status
        CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED'));

-- The review columns must agree with the status. For example, a VERIFIED
-- student always has a reviewer, and a REJECTED one always has a reason.
ALTER TABLE students
    ADD CONSTRAINT chk_student_review_details
        CHECK (
            (verification_status = 'PENDING'
                AND reviewed_at IS NULL AND reviewed_by IS NULL AND rejection_reason IS NULL)
            OR (verification_status = 'VERIFIED'
                AND reviewed_at IS NOT NULL AND reviewed_by IS NOT NULL AND rejection_reason IS NULL)
            OR (verification_status = 'REJECTED'
                AND reviewed_at IS NOT NULL AND reviewed_by IS NOT NULL
                AND rejection_reason IS NOT NULL AND btrim(rejection_reason) <> '')
        );

COMMIT;

-- Check the result:
--   \d students
--   SELECT verification_status, count(*) FROM students GROUP BY verification_status;
--
-- To undo it (this deletes all review information):
--   ALTER TABLE students
--       DROP COLUMN verification_status, DROP COLUMN reviewed_at,
--       DROP COLUMN reviewed_by, DROP COLUMN rejection_reason;
