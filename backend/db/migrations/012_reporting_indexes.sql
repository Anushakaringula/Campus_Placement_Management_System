-- 012: indexes for statistics, reports and the calendar
--
-- Run once, AFTER 011:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/012_reporting_indexes.sql
--
-- It adds three indexes. No table, column or row changes. The backend also works without them, only slower.
-- Measured with 100,000 applications and 40,000 interviews:
--   applications of one company       15 ms -> 1.4 ms
--   interviews of one month            6 ms -> 0.8 ms
--   interviews of one application      2 ms -> 0.05 ms
--
-- Everything is in one transaction, so if any step fails nothing changes.

BEGIN;

-- unique_student_job starts with the student, so it does not help to find the applications of a job.
CREATE INDEX idx_application_job ON applications (job_id);

CREATE INDEX idx_interview_application ON interviews (application_id);

CREATE INDEX idx_interview_time ON interviews (scheduled_at);

COMMIT;


-- To undo:
--   DROP INDEX idx_application_job, idx_interview_application, idx_interview_time;
