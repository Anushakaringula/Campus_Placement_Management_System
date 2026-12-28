-- V3: the database itself refuses roles, statuses, modes, grades and years that the application never uses.
--
-- It changes no row. If an old row breaks one of the rules, the whole file fails and names the rule, the old
-- version of the backend keeps running, and somebody has to look at that row first.
--
-- The lists are those of the Java enums, and the limits are those of the request classes. SchemaRulesApiTest
-- compares them. A new value of one of these enums needs a migration too.
-- Notification types and audit actions have no list on purpose: new modules add theirs without a migration.

ALTER TABLE public.users
    ADD CONSTRAINT chk_user_role CHECK (role::text IN ('STUDENT', 'TPO', 'COMPANY'));

-- A CHECK accepts NULL, so a status also has to be NOT NULL.
ALTER TABLE public.applications
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT chk_application_status CHECK (status::text IN ('APPLIED', 'SHORTLISTED', 'SELECTED', 'REJECTED', 'WITHDRAWN'));

ALTER TABLE public.jobs
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT chk_job_status CHECK (status::text IN ('DRAFT', 'PUBLISHED', 'CLOSED')),
    ADD CONSTRAINT chk_job_cgpa CHECK (minimum_cgpa BETWEEN 0 AND 10),
    ADD CONSTRAINT chk_job_salary CHECK (salary >= 0);

ALTER TABLE public.interviews
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT chk_interview_status CHECK (status::text IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
    ADD CONSTRAINT chk_interview_mode CHECK (mode::text IN ('ONLINE', 'OFFLINE'));

ALTER TABLE public.placement_drives
    ALTER COLUMN status SET NOT NULL,
    ADD CONSTRAINT chk_drive_status CHECK (status::text IN ('SCHEDULED', 'ONGOING', 'COMPLETED', 'CANCELLED')),
    ADD CONSTRAINT chk_drive_mode CHECK (mode::text IN ('ONLINE', 'OFFLINE', 'HYBRID'));

-- A round without a fixed time and place has no mode.
ALTER TABLE public.recruitment_rounds
    ADD CONSTRAINT chk_round_type CHECK (type::text IN ('APTITUDE', 'TECHNICAL_MCQ', 'CODING', 'GROUP_DISCUSSION',
        'TECHNICAL_INTERVIEW', 'HR_INTERVIEW', 'CUSTOM')),
    ADD CONSTRAINT chk_round_mode CHECK (mode::text IN ('ONLINE', 'OFFLINE'));

ALTER TABLE public.students
    ADD CONSTRAINT chk_student_cgpa CHECK (cgpa BETWEEN 0 AND 10),
    ADD CONSTRAINT chk_student_year CHECK (graduation_year BETWEEN 2000 AND 2100);

ALTER TABLE public.job_graduation_years
    ADD CONSTRAINT chk_job_year CHECK (graduation_year BETWEEN 2000 AND 2100);
