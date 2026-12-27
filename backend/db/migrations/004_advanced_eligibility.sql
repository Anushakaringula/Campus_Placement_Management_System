-- 004: standard branches, more academic details, skills and job eligibility rules
--
-- Run once, BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/004_advanced_eligibility.sql
--
-- It adds five tables and empty columns. No student loses or changes a value, and every
-- VERIFIED student stays VERIFIED. Existing jobs keep their rules.
-- Everything is in one transaction, so if any step fails nothing changes.

BEGIN;

-- 1. Standard branches. To add one later:
--    INSERT INTO branches (code, name) VALUES ('BIOTECH', 'Biotechnology');
CREATE TABLE branches (
    code VARCHAR(20)  NOT NULL,
    name VARCHAR(100) NOT NULL,

    CONSTRAINT branches_pkey PRIMARY KEY (code),
    CONSTRAINT branches_name_key UNIQUE (name),
    CONSTRAINT chk_branch_code CHECK (code ~ '^[A-Z][A-Z0-9]*$')
);

INSERT INTO branches (code, name) VALUES
    ('AIML',  'Artificial Intelligence and Machine Learning'),
    ('CHEM',  'Chemical Engineering'),
    ('CIVIL', 'Civil Engineering'),
    ('CSE',   'Computer Science and Engineering'),
    ('ECE',   'Electronics and Communication Engineering'),
    ('EEE',   'Electrical and Electronics Engineering'),
    ('IT',    'Information Technology'),
    ('MECH',  'Mechanical Engineering'),
    ('MME',   'Metallurgical and Materials Engineering');

-- 2. Student details. NULL means "not provided".
ALTER TABLE students
    ADD COLUMN branch_code              VARCHAR(20),
    ADD COLUMN degree                   VARCHAR(20),
    ADD COLUMN tenth_percentage         NUMERIC(5,2),
    -- What the student completed between 10th class and the degree.
    ADD COLUMN pre_degree_qualification VARCHAR(20),
    ADD COLUMN pre_degree_percentage    NUMERIC(5,2),
    -- Backlogs not cleared yet, and all backlogs ever, including cleared ones.
    ADD COLUMN active_backlogs          INTEGER,
    ADD COLUMN total_backlogs           INTEGER,

    ADD CONSTRAINT fk_student_branch FOREIGN KEY (branch_code) REFERENCES branches(code),
    ADD CONSTRAINT chk_student_degree CHECK (
        degree IN ('BTECH', 'MTECH', 'BSC', 'MSC', 'BCA', 'MCA', 'MBA', 'OTHER')),
    ADD CONSTRAINT chk_student_tenth CHECK (tenth_percentage BETWEEN 0 AND 100),
    ADD CONSTRAINT chk_student_pre_degree CHECK (
        num_nulls(pre_degree_qualification, pre_degree_percentage) = 2
        OR (num_nulls(pre_degree_qualification, pre_degree_percentage) = 0
            AND pre_degree_qualification IN ('TWELFTH', 'PUC', 'DIPLOMA')
            AND pre_degree_percentage BETWEEN 0 AND 100)),
    ADD CONSTRAINT chk_student_backlogs CHECK (
        num_nulls(active_backlogs, total_backlogs) = 2
        OR (num_nulls(active_backlogs, total_backlogs) = 0
            AND active_backlogs >= 0 AND active_backlogs <= total_backlogs));

-- 3. Link existing students to a standard branch, but only for spellings that are certain.
--    The original text in students.branch is not changed. Everyone else keeps branch_code
--    NULL and can choose a branch in the application.
UPDATE students s
SET branch_code = known.code
FROM (VALUES
    ('aiml', 'AIML'), ('artificialintelligenceandmachinelearning', 'AIML'),
    ('chem', 'CHEM'), ('chemical', 'CHEM'), ('chemicalengineering', 'CHEM'),
    ('civil', 'CIVIL'), ('civilengineering', 'CIVIL'),
    ('cse', 'CSE'), ('computerscience', 'CSE'), ('computerscienceengineering', 'CSE'),
    ('computerscienceandengineering', 'CSE'),
    ('ece', 'ECE'), ('electronicsandcommunicationengineering', 'ECE'),
    ('electronicsandcommunication', 'ECE'),
    ('eee', 'EEE'), ('electricalandelectronicsengineering', 'EEE'),
    ('electricalandelectronics', 'EEE'),
    ('it', 'IT'), ('informationtechnology', 'IT'),
    ('mech', 'MECH'), ('mechanical', 'MECH'), ('mechanicalengineering', 'MECH'),
    ('mme', 'MME'), ('metallurgy', 'MME'), ('metallurgicalandmaterialsengineering', 'MME')
) AS known (spelling, code)
-- "Computer Science & Engineering" becomes "computerscienceandengineering".
WHERE regexp_replace(replace(lower(s.branch), '&', 'and'), '[^a-z0-9]', '', 'g') = known.spelling;

-- 4. Skills that students declare themselves. Nobody verifies them.
CREATE TABLE student_skills (
    student_id BIGINT      NOT NULL,
    skill      VARCHAR(50) NOT NULL,

    CONSTRAINT student_skills_pkey PRIMARY KEY (student_id, skill),
    CONSTRAINT fk_skill_student FOREIGN KEY (student_id) REFERENCES students(id),
    CONSTRAINT chk_student_skill CHECK (btrim(skill) <> '')
);

-- "Java" and "java" are the same skill.
CREATE UNIQUE INDEX unique_student_skill ON student_skills (student_id, lower(skill));

-- 5. Eligibility rules of a job. NULL, or no row in a table below, means "no such rule".
ALTER TABLE jobs
    ADD COLUMN minimum_tenth_percentage      NUMERIC(5,2),
    ADD COLUMN minimum_pre_degree_percentage NUMERIC(5,2),
    ADD COLUMN maximum_active_backlogs       INTEGER,
    ADD COLUMN maximum_total_backlogs        INTEGER,

    ADD CONSTRAINT chk_job_percentages CHECK (
        minimum_tenth_percentage BETWEEN 0 AND 100
        AND minimum_pre_degree_percentage BETWEEN 0 AND 100),
    ADD CONSTRAINT chk_job_backlogs CHECK (
        maximum_active_backlogs >= 0 AND maximum_total_backlogs >= 0);

CREATE TABLE job_eligible_branches (
    job_id      BIGINT      NOT NULL,
    branch_code VARCHAR(20) NOT NULL,

    CONSTRAINT job_eligible_branches_pkey PRIMARY KEY (job_id, branch_code),
    CONSTRAINT fk_eligible_branch_job FOREIGN KEY (job_id) REFERENCES jobs(id),
    CONSTRAINT fk_eligible_branch FOREIGN KEY (branch_code) REFERENCES branches(code)
);

CREATE TABLE job_graduation_years (
    job_id          BIGINT  NOT NULL,
    graduation_year INTEGER NOT NULL,

    CONSTRAINT job_graduation_years_pkey PRIMARY KEY (job_id, graduation_year),
    CONSTRAINT fk_graduation_year_job FOREIGN KEY (job_id) REFERENCES jobs(id)
);

CREATE TABLE job_required_skills (
    job_id BIGINT      NOT NULL,
    skill  VARCHAR(50) NOT NULL,

    CONSTRAINT job_required_skills_pkey PRIMARY KEY (job_id, skill),
    CONSTRAINT fk_required_skill_job FOREIGN KEY (job_id) REFERENCES jobs(id),
    CONSTRAINT chk_required_skill CHECK (btrim(skill) <> '')
);

CREATE UNIQUE INDEX unique_required_skill ON job_required_skills (job_id, lower(skill));

-- 6. A job can now accept several years. The old single year is copied, so existing jobs
--    behave as before. The old column stays, but the application no longer uses it.
INSERT INTO job_graduation_years (job_id, graduation_year)
SELECT id, graduation_year FROM jobs WHERE graduation_year IS NOT NULL;

COMMENT ON COLUMN jobs.graduation_year IS
    'Not used since migration 004. See job_graduation_years.';

COMMIT;

-- Check the result:
--   SELECT branch, branch_code, count(*) FROM students GROUP BY branch, branch_code ORDER BY 2 NULLS FIRST;
--   SELECT verification_status, count(*) FROM students GROUP BY verification_status;
--   SELECT count(*) FROM jobs WHERE graduation_year IS NOT NULL;   -- the same as:
--   SELECT count(*) FROM job_graduation_years;
--
-- Rows with an empty branch_code have a branch the script did not recognise. The student can
-- choose the right one in their profile, which the TPO then reviews. Or you can set it yourself:
--   UPDATE students SET branch_code = 'CSE' WHERE id = ...;
--
-- To undo it. This deletes the new details, all skills and all new job rules. The old
-- branch texts and the old single graduation year are still there:
--   BEGIN;
--   DROP TABLE job_required_skills, job_graduation_years, job_eligible_branches, student_skills;
--   ALTER TABLE jobs DROP COLUMN minimum_tenth_percentage, DROP COLUMN minimum_pre_degree_percentage,
--       DROP COLUMN maximum_active_backlogs, DROP COLUMN maximum_total_backlogs;
--   ALTER TABLE students DROP COLUMN branch_code, DROP COLUMN degree, DROP COLUMN tenth_percentage,
--       DROP COLUMN pre_degree_qualification, DROP COLUMN pre_degree_percentage,
--       DROP COLUMN active_backlogs, DROP COLUMN total_backlogs;
--   DROP TABLE branches;
--   COMMENT ON COLUMN jobs.graduation_year IS NULL;
--   COMMIT;
