-- V1: the complete schema and the required reference data (branches and the default placement policy).
--
-- It equals the hand-written migrations 001 to 012 in backend/db/migrations, which Flyway does not run.
-- A new database is created from this file. An existing database that already has all of 001 to 012 is
-- marked with "scripts/db.sh local baseline" instead, and this file is then never executed there.
--
-- Never edit this file after it has run anywhere: Flyway compares its checksum. Add a V3__... file.

-- refuse_audit_change()

CREATE FUNCTION public.refuse_audit_change() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only: % is not allowed', TG_OP
        USING ERRCODE = 'restrict_violation';
END;
$$;

-- applications

CREATE TABLE public.applications (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    job_id bigint NOT NULL,
    applied_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    status character varying(30) DEFAULT 'APPLIED'::character varying,
    resume_url character varying(255),
    resume_id bigint,
    CONSTRAINT chk_application_one_resume CHECK (((resume_id IS NULL) OR (resume_url IS NULL)))
);

-- applications_id_seq

ALTER TABLE public.applications ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.applications_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- audit_logs

CREATE TABLE public.audit_logs (
    id bigint NOT NULL,
    occurred_at timestamp without time zone NOT NULL,
    actor_id bigint,
    actor_name character varying(100) NOT NULL,
    actor_role character varying(20),
    action character varying(50) NOT NULL,
    resource_type character varying(30) NOT NULL,
    resource_id bigint NOT NULL,
    resource_label character varying(255) NOT NULL,
    previous_state jsonb,
    new_state jsonb NOT NULL,
    CONSTRAINT chk_audit_actor CHECK (((actor_id IS NULL) = (actor_role IS NULL))),
    CONSTRAINT chk_audit_role CHECK (((actor_role)::text = ANY (ARRAY[('STUDENT'::character varying)::text, ('COMPANY'::character varying)::text, ('TPO'::character varying)::text]))),
    CONSTRAINT chk_audit_states CHECK (((jsonb_typeof(new_state) = 'object'::text) AND ((previous_state IS NULL) OR (jsonb_typeof(previous_state) = 'object'::text))))
);

-- audit_logs_id_seq

ALTER TABLE public.audit_logs ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.audit_logs_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- branches

CREATE TABLE public.branches (
    code character varying(20) NOT NULL,
    name character varying(100) NOT NULL,
    CONSTRAINT chk_branch_code CHECK (((code)::text ~ '^[A-Z][A-Z0-9]*$'::text))
);

-- companies

CREATE TABLE public.companies (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    company_name character varying(150) NOT NULL,
    website character varying(255),
    industry character varying(100),
    location character varying(150),
    contact_person character varying(100),
    contact_email character varying(150)
);

-- companies_id_seq

ALTER TABLE public.companies ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.companies_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- drive_booking_requests

CREATE TABLE public.drive_booking_requests (
    id bigint NOT NULL,
    slot_id bigint NOT NULL,
    company_id bigint NOT NULL,
    requested_start_at timestamp without time zone NOT NULL,
    requested_end_at timestamp without time zone NOT NULL,
    drive_title character varying(150) NOT NULL,
    mode character varying(20) NOT NULL,
    expected_participants integer NOT NULL,
    registration_deadline date NOT NULL,
    recruitment_rounds character varying(2000) NOT NULL,
    infrastructure_requirements character varying(2000),
    additional_notes character varying(2000),
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    rejection_reason character varying(500),
    reviewed_by bigint,
    requested_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    reviewed_at timestamp without time zone,
    CONSTRAINT chk_booking_mode CHECK (((mode)::text = ANY (ARRAY[('ONLINE'::character varying)::text, ('OFFLINE'::character varying)::text, ('HYBRID'::character varying)::text]))),
    CONSTRAINT chk_booking_participants CHECK ((expected_participants > 0)),
    CONSTRAINT chk_booking_rejection CHECK ((((status)::text = 'REJECTED'::text) = (rejection_reason IS NOT NULL))),
    CONSTRAINT chk_booking_review CHECK ((((reviewed_by IS NULL) = (reviewed_at IS NULL)) AND (((status)::text <> 'PENDING'::text) OR (reviewed_at IS NULL)) AND (((status)::text <> ALL (ARRAY[('APPROVED'::character varying)::text, ('REJECTED'::character varying)::text])) OR (reviewed_at IS NOT NULL)))),
    CONSTRAINT chk_booking_status CHECK (((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('APPROVED'::character varying)::text, ('REJECTED'::character varying)::text, ('CANCELLED'::character varying)::text]))),
    CONSTRAINT chk_booking_times CHECK ((requested_end_at > requested_start_at))
);

-- drive_booking_requests_id_seq

ALTER TABLE public.drive_booking_requests ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.drive_booking_requests_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- drive_slots

CREATE TABLE public.drive_slots (
    id bigint NOT NULL,
    start_at timestamp without time zone NOT NULL,
    end_at timestamp without time zone NOT NULL,
    status character varying(20) DEFAULT 'AVAILABLE'::character varying NOT NULL,
    created_by bigint NOT NULL,
    notes character varying(500),
    block_reason character varying(255),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_slot_block_reason CHECK ((((status)::text = 'BLOCKED'::text) = (block_reason IS NOT NULL))),
    CONSTRAINT chk_slot_status CHECK (((status)::text = ANY (ARRAY[('AVAILABLE'::character varying)::text, ('RESERVED'::character varying)::text, ('BOOKED'::character varying)::text, ('BLOCKED'::character varying)::text]))),
    CONSTRAINT chk_slot_times CHECK (((end_at > start_at) AND ((start_at)::date = (end_at)::date)))
);

-- drive_slots_id_seq

ALTER TABLE public.drive_slots ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.drive_slots_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- interviews

CREATE TABLE public.interviews (
    id bigint NOT NULL,
    application_id bigint NOT NULL,
    round_name character varying(100) NOT NULL,
    scheduled_at timestamp without time zone NOT NULL,
    mode character varying(20) NOT NULL,
    venue character varying(255),
    meeting_link character varying(500),
    status character varying(30) DEFAULT 'SCHEDULED'::character varying,
    feedback text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    round_id bigint
);

-- interviews_id_seq

ALTER TABLE public.interviews ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.interviews_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- job_eligible_branches

CREATE TABLE public.job_eligible_branches (
    job_id bigint NOT NULL,
    branch_code character varying(20) NOT NULL
);

-- job_graduation_years

CREATE TABLE public.job_graduation_years (
    job_id bigint NOT NULL,
    graduation_year integer NOT NULL
);

-- job_required_skills

CREATE TABLE public.job_required_skills (
    job_id bigint NOT NULL,
    skill character varying(50) NOT NULL,
    CONSTRAINT chk_required_skill CHECK ((btrim((skill)::text) <> ''::text))
);

-- jobs

CREATE TABLE public.jobs (
    id bigint NOT NULL,
    company_id bigint NOT NULL,
    title character varying(150) NOT NULL,
    description text,
    location character varying(150),
    minimum_cgpa numeric(4,2),
    graduation_year integer,
    salary numeric(10,2),
    application_deadline date,
    status character varying(20) DEFAULT 'DRAFT'::character varying,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    drive_id bigint,
    minimum_tenth_percentage numeric(5,2),
    minimum_pre_degree_percentage numeric(5,2),
    maximum_active_backlogs integer,
    maximum_total_backlogs integer,
    CONSTRAINT chk_job_backlogs CHECK (((maximum_active_backlogs >= 0) AND (maximum_total_backlogs >= 0))),
    CONSTRAINT chk_job_percentages CHECK (((minimum_tenth_percentage >= (0)::numeric) AND (minimum_tenth_percentage <= (100)::numeric) AND ((minimum_pre_degree_percentage >= (0)::numeric) AND (minimum_pre_degree_percentage <= (100)::numeric))))
);

-- COLUMN jobs.graduation_year

COMMENT ON COLUMN public.jobs.graduation_year IS 'Not used since migration 004. See job_graduation_years.';

-- jobs_id_seq

ALTER TABLE public.jobs ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.jobs_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- notification_emails

CREATE TABLE public.notification_emails (
    notification_id bigint NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    next_attempt_at timestamp without time zone NOT NULL,
    sent_at timestamp without time zone,
    last_error character varying(100),
    CONSTRAINT chk_email_attempts CHECK ((attempts >= 0)),
    CONSTRAINT chk_email_sent CHECK ((((status)::text = 'SENT'::text) = (sent_at IS NOT NULL))),
    CONSTRAINT chk_email_status CHECK (((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('SENT'::character varying)::text, ('FAILED'::character varying)::text])))
);

-- notifications

CREATE TABLE public.notifications (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    type character varying(50) NOT NULL,
    title character varying(150) NOT NULL,
    message character varying(1000) NOT NULL,
    resource_id bigint NOT NULL,
    repeatable boolean NOT NULL,
    created_at timestamp without time zone NOT NULL,
    read_at timestamp without time zone
);

-- notifications_id_seq

ALTER TABLE public.notifications ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.notifications_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- offers

CREATE TABLE public.offers (
    id bigint NOT NULL,
    application_id bigint NOT NULL,
    job_title character varying(150) NOT NULL,
    annual_compensation numeric(10,2) NOT NULL,
    employment_type character varying(30) NOT NULL,
    work_location character varying(150) NOT NULL,
    joining_date date NOT NULL,
    acceptance_deadline timestamp without time zone NOT NULL,
    additional_instructions character varying(2000),
    status character varying(20) NOT NULL,
    released_at timestamp without time zone NOT NULL,
    closed_at timestamp without time zone,
    reason character varying(500),
    CONSTRAINT chk_offer_accepted_in_time CHECK ((((status)::text <> 'ACCEPTED'::text) OR (closed_at < acceptance_deadline))),
    CONSTRAINT chk_offer_closed CHECK (((closed_at IS NULL) = ((status)::text = 'RELEASED'::text))),
    CONSTRAINT chk_offer_compensation CHECK ((annual_compensation > (0)::numeric)),
    CONSTRAINT chk_offer_dates CHECK (((acceptance_deadline > released_at) AND (joining_date >= (acceptance_deadline)::date))),
    CONSTRAINT chk_offer_reason CHECK ((((reason IS NULL) OR ((status)::text = ANY (ARRAY[('DECLINED'::character varying)::text, ('REVOKED'::character varying)::text]))) AND (((status)::text <> 'REVOKED'::text) OR (reason IS NOT NULL)))),
    CONSTRAINT chk_offer_status CHECK (((status)::text = ANY (ARRAY[('RELEASED'::character varying)::text, ('ACCEPTED'::character varying)::text, ('DECLINED'::character varying)::text, ('EXPIRED'::character varying)::text, ('REVOKED'::character varying)::text]))),
    CONSTRAINT chk_offer_type CHECK (((employment_type)::text = ANY (ARRAY[('FULL_TIME'::character varying)::text, ('INTERNSHIP'::character varying)::text, ('INTERNSHIP_THEN_FULL_TIME'::character varying)::text, ('CONTRACT'::character varying)::text])))
);

-- offers_id_seq

ALTER TABLE public.offers ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.offers_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- password_reset_tokens

CREATE TABLE public.password_reset_tokens (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    token_hash character varying(64) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_reset_token_expiry CHECK ((expires_at > created_at)),
    CONSTRAINT chk_reset_token_hash CHECK (((token_hash)::text ~ '^[0-9a-f]{64}$'::text))
);

-- password_reset_tokens_id_seq

ALTER TABLE public.password_reset_tokens ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.password_reset_tokens_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- pending_file_deletions

CREATE TABLE public.pending_file_deletions (
    storage_key character varying(100) NOT NULL,
    delete_after timestamp without time zone NOT NULL
);

-- placement_drives

CREATE TABLE public.placement_drives (
    id bigint NOT NULL,
    company_id bigint NOT NULL,
    drive_date date NOT NULL,
    registration_deadline date,
    mode character varying(20) NOT NULL,
    venue character varying(255),
    status character varying(30) DEFAULT 'SCHEDULED'::character varying,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    title character varying(150),
    slot_id bigint,
    booking_request_id bigint,
    start_at timestamp without time zone,
    end_at timestamp without time zone,
    CONSTRAINT chk_drive_schedule CHECK (((num_nulls(slot_id, start_at, end_at) = 3) OR ((num_nulls(slot_id, start_at, end_at) = 0) AND (end_at > start_at) AND (drive_date = (start_at)::date))))
);

-- placement_drives_id_seq

ALTER TABLE public.placement_drives ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.placement_drives_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- placement_policies

CREATE TABLE public.placement_policies (
    id bigint NOT NULL,
    placement_starts_at character varying(20) NOT NULL,
    placed_students character varying(20) NOT NULL,
    maximum_accepted_offers integer,
    dream_minimum_salary numeric(10,2),
    dream_minimum_increase numeric(6,2),
    verification_required boolean NOT NULL,
    version bigint NOT NULL,
    updated_at timestamp without time zone,
    updated_by bigint,
    CONSTRAINT chk_policy_dream CHECK ((((placed_students)::text = 'DREAM_JOBS'::text) = ((dream_minimum_salary IS NOT NULL) OR (dream_minimum_increase IS NOT NULL)))),
    CONSTRAINT chk_policy_increase CHECK (((dream_minimum_increase IS NULL) OR ((placement_starts_at)::text = 'OFFER_ACCEPTANCE'::text))),
    CONSTRAINT chk_policy_maximum CHECK (((maximum_accepted_offers >= 1) AND (maximum_accepted_offers <= 20))),
    CONSTRAINT chk_policy_placed CHECK (((placed_students)::text = ANY ((ARRAY['NO_JOBS'::character varying, 'DREAM_JOBS'::character varying, 'ANY_JOB'::character varying])::text[]))),
    CONSTRAINT chk_policy_positive CHECK (((dream_minimum_salary > (0)::numeric) AND (dream_minimum_increase > (0)::numeric))),
    CONSTRAINT chk_policy_reachable CHECK (((maximum_accepted_offers IS NULL) OR (maximum_accepted_offers > 1) OR ((placement_starts_at)::text = 'SELECTION'::text) OR ((placed_students)::text = 'NO_JOBS'::text))),
    CONSTRAINT chk_policy_single CHECK ((id = 1)),
    CONSTRAINT chk_policy_start CHECK (((placement_starts_at)::text = ANY ((ARRAY['SELECTION'::character varying, 'OFFER_ACCEPTANCE'::character varying])::text[]))),
    CONSTRAINT chk_policy_updated CHECK (((updated_at IS NULL) = (updated_by IS NULL)))
);

-- placement_policy_years

CREATE TABLE public.placement_policy_years (
    policy_id bigint NOT NULL,
    graduation_year integer NOT NULL,
    CONSTRAINT chk_policy_year CHECK (((graduation_year >= 2000) AND (graduation_year <= 2100)))
);

-- recruitment_rounds

CREATE TABLE public.recruitment_rounds (
    id bigint NOT NULL,
    job_id bigint NOT NULL,
    sequence_number integer NOT NULL,
    type character varying(30) NOT NULL,
    name character varying(100) NOT NULL,
    mandatory boolean NOT NULL,
    instructions text,
    scheduled_at timestamp without time zone,
    mode character varying(20),
    venue character varying(255),
    meeting_link character varying(500),
    status character varying(20) NOT NULL,
    opened_at timestamp without time zone,
    published_at timestamp without time zone,
    cancelled_at timestamp without time zone,
    cancel_reason character varying(500),
    replaces_round_id bigint,
    CONSTRAINT chk_round_sequence CHECK ((sequence_number > 0)),
    CONSTRAINT chk_round_skipped CHECK ((((status)::text <> 'SKIPPED'::text) OR (NOT mandatory))),
    CONSTRAINT chk_round_status CHECK (((status)::text = ANY (ARRAY[('PLANNED'::character varying)::text, ('OPEN'::character varying)::text, ('PUBLISHED'::character varying)::text, ('SKIPPED'::character varying)::text, ('CANCELLED'::character varying)::text]))),
    CONSTRAINT chk_round_times CHECK ((((opened_at IS NOT NULL) = ((status)::text = ANY (ARRAY[('OPEN'::character varying)::text, ('PUBLISHED'::character varying)::text, ('CANCELLED'::character varying)::text]))) AND ((published_at IS NOT NULL) = ((status)::text = 'PUBLISHED'::text)) AND ((cancelled_at IS NOT NULL) = ((status)::text = 'CANCELLED'::text)) AND ((cancel_reason IS NOT NULL) = ((status)::text = 'CANCELLED'::text))))
);

-- recruitment_rounds_id_seq

ALTER TABLE public.recruitment_rounds ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.recruitment_rounds_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- result_corrections

CREATE TABLE public.result_corrections (
    id bigint NOT NULL,
    result_id bigint NOT NULL,
    previous_status character varying(20) NOT NULL,
    new_status character varying(20) NOT NULL,
    reason character varying(500) NOT NULL,
    corrected_at timestamp without time zone NOT NULL,
    CONSTRAINT chk_correction_status CHECK ((((previous_status)::text = ANY (ARRAY[('PASSED'::character varying)::text, ('FAILED'::character varying)::text, ('ABSENT'::character varying)::text])) AND ((new_status)::text = ANY (ARRAY[('PASSED'::character varying)::text, ('FAILED'::character varying)::text, ('ABSENT'::character varying)::text])) AND ((previous_status)::text <> (new_status)::text)))
);

-- result_corrections_id_seq

ALTER TABLE public.result_corrections ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.result_corrections_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- resumes

CREATE TABLE public.resumes (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    version integer NOT NULL,
    file_name character varying(150) NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 character(64) NOT NULL,
    storage_key character varying(100) NOT NULL,
    is_default boolean NOT NULL,
    uploaded_at timestamp without time zone NOT NULL,
    CONSTRAINT chk_resume_size CHECK ((size_bytes > 0)),
    CONSTRAINT chk_resume_version CHECK ((version > 0))
);

-- resumes_id_seq

ALTER TABLE public.resumes ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.resumes_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- round_results

CREATE TABLE public.round_results (
    id bigint NOT NULL,
    round_id bigint NOT NULL,
    application_id bigint NOT NULL,
    status character varying(20) NOT NULL,
    feedback text,
    version integer NOT NULL,
    ended_application boolean DEFAULT false NOT NULL,
    CONSTRAINT chk_result_status CHECK (((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('PRESENT'::character varying)::text, ('PASSED'::character varying)::text, ('FAILED'::character varying)::text, ('ABSENT'::character varying)::text])))
);

-- round_results_id_seq

ALTER TABLE public.round_results ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.round_results_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- student_skills

CREATE TABLE public.student_skills (
    student_id bigint NOT NULL,
    skill character varying(50) NOT NULL,
    CONSTRAINT chk_student_skill CHECK ((btrim((skill)::text) <> ''::text))
);

-- students

CREATE TABLE public.students (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    roll_number character varying(30) NOT NULL,
    branch character varying(50) NOT NULL,
    graduation_year integer NOT NULL,
    cgpa numeric(4,2),
    phone_number character varying(15),
    verification_status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    reviewed_at timestamp without time zone,
    reviewed_by bigint,
    rejection_reason character varying(500),
    branch_code character varying(20),
    degree character varying(20),
    tenth_percentage numeric(5,2),
    pre_degree_qualification character varying(20),
    pre_degree_percentage numeric(5,2),
    active_backlogs integer,
    total_backlogs integer,
    last_resume_version integer DEFAULT 0 NOT NULL,
    CONSTRAINT chk_student_backlogs CHECK (((num_nulls(active_backlogs, total_backlogs) = 2) OR ((num_nulls(active_backlogs, total_backlogs) = 0) AND (active_backlogs >= 0) AND (active_backlogs <= total_backlogs)))),
    CONSTRAINT chk_student_degree CHECK (((degree)::text = ANY (ARRAY[('BTECH'::character varying)::text, ('MTECH'::character varying)::text, ('BSC'::character varying)::text, ('MSC'::character varying)::text, ('BCA'::character varying)::text, ('MCA'::character varying)::text, ('MBA'::character varying)::text, ('OTHER'::character varying)::text]))),
    CONSTRAINT chk_student_pre_degree CHECK (((num_nulls(pre_degree_qualification, pre_degree_percentage) = 2) OR ((num_nulls(pre_degree_qualification, pre_degree_percentage) = 0) AND ((pre_degree_qualification)::text = ANY (ARRAY[('TWELFTH'::character varying)::text, ('PUC'::character varying)::text, ('DIPLOMA'::character varying)::text])) AND ((pre_degree_percentage >= (0)::numeric) AND (pre_degree_percentage <= (100)::numeric))))),
    CONSTRAINT chk_student_review_details CHECK (((((verification_status)::text = 'PENDING'::text) AND (reviewed_at IS NULL) AND (reviewed_by IS NULL) AND (rejection_reason IS NULL)) OR (((verification_status)::text = 'VERIFIED'::text) AND (reviewed_at IS NOT NULL) AND (reviewed_by IS NOT NULL) AND (rejection_reason IS NULL)) OR (((verification_status)::text = 'REJECTED'::text) AND (reviewed_at IS NOT NULL) AND (reviewed_by IS NOT NULL) AND (rejection_reason IS NOT NULL) AND (btrim((rejection_reason)::text) <> ''::text)))),
    CONSTRAINT chk_student_tenth CHECK (((tenth_percentage >= (0)::numeric) AND (tenth_percentage <= (100)::numeric))),
    CONSTRAINT chk_student_verification_status CHECK (((verification_status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('VERIFIED'::character varying)::text, ('REJECTED'::character varying)::text])))
);

-- students_id_seq

ALTER TABLE public.students ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.students_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- users

CREATE TABLE public.users (
    id bigint NOT NULL,
    name character varying(100) NOT NULL,
    email character varying(150) NOT NULL,
    password character varying(255) NOT NULL,
    role character varying(20) NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);

-- users_id_seq

ALTER TABLE public.users ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.users_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

-- applications applications_pkey

ALTER TABLE ONLY public.applications
    ADD CONSTRAINT applications_pkey PRIMARY KEY (id);

-- audit_logs audit_logs_pkey

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_pkey PRIMARY KEY (id);

-- branches branches_name_key

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT branches_name_key UNIQUE (name);

-- branches branches_pkey

ALTER TABLE ONLY public.branches
    ADD CONSTRAINT branches_pkey PRIMARY KEY (code);

-- placement_drives chk_active_drive_has_slot

ALTER TABLE public.placement_drives
    ADD CONSTRAINT chk_active_drive_has_slot CHECK (((slot_id IS NOT NULL) OR ((status)::text = ANY (ARRAY[('COMPLETED'::character varying)::text, ('CANCELLED'::character varying)::text])))) NOT VALID;

-- companies companies_pkey

ALTER TABLE ONLY public.companies
    ADD CONSTRAINT companies_pkey PRIMARY KEY (id);

-- companies companies_user_id_key

ALTER TABLE ONLY public.companies
    ADD CONSTRAINT companies_user_id_key UNIQUE (user_id);

-- drive_booking_requests drive_booking_requests_pkey

ALTER TABLE ONLY public.drive_booking_requests
    ADD CONSTRAINT drive_booking_requests_pkey PRIMARY KEY (id);

-- drive_slots drive_slots_pkey

ALTER TABLE ONLY public.drive_slots
    ADD CONSTRAINT drive_slots_pkey PRIMARY KEY (id);

-- interviews interviews_pkey

ALTER TABLE ONLY public.interviews
    ADD CONSTRAINT interviews_pkey PRIMARY KEY (id);

-- job_eligible_branches job_eligible_branches_pkey

ALTER TABLE ONLY public.job_eligible_branches
    ADD CONSTRAINT job_eligible_branches_pkey PRIMARY KEY (job_id, branch_code);

-- job_graduation_years job_graduation_years_pkey

ALTER TABLE ONLY public.job_graduation_years
    ADD CONSTRAINT job_graduation_years_pkey PRIMARY KEY (job_id, graduation_year);

-- job_required_skills job_required_skills_pkey

ALTER TABLE ONLY public.job_required_skills
    ADD CONSTRAINT job_required_skills_pkey PRIMARY KEY (job_id, skill);

-- jobs jobs_pkey

ALTER TABLE ONLY public.jobs
    ADD CONSTRAINT jobs_pkey PRIMARY KEY (id);

-- placement_drives no_overlapping_drives

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT no_overlapping_drives EXCLUDE USING gist (tsrange(start_at, end_at, '[)'::text) WITH &&) WHERE ((((status)::text = ANY (ARRAY[('SCHEDULED'::character varying)::text, ('ONGOING'::character varying)::text])) AND (start_at IS NOT NULL)));

-- drive_slots no_overlapping_slots

ALTER TABLE ONLY public.drive_slots
    ADD CONSTRAINT no_overlapping_slots EXCLUDE USING gist (tsrange(start_at, end_at, '[)'::text) WITH &&);

-- notification_emails notification_emails_pkey

ALTER TABLE ONLY public.notification_emails
    ADD CONSTRAINT notification_emails_pkey PRIMARY KEY (notification_id);

-- notifications notifications_pkey

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_pkey PRIMARY KEY (id);

-- offers offers_pkey

ALTER TABLE ONLY public.offers
    ADD CONSTRAINT offers_pkey PRIMARY KEY (id);

-- password_reset_tokens password_reset_tokens_pkey

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_pkey PRIMARY KEY (id);

-- pending_file_deletions pending_file_deletions_pkey

ALTER TABLE ONLY public.pending_file_deletions
    ADD CONSTRAINT pending_file_deletions_pkey PRIMARY KEY (storage_key);

-- placement_drives placement_drives_pkey

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT placement_drives_pkey PRIMARY KEY (id);

-- placement_policies placement_policies_pkey

ALTER TABLE ONLY public.placement_policies
    ADD CONSTRAINT placement_policies_pkey PRIMARY KEY (id);

-- placement_policy_years placement_policy_years_pkey

ALTER TABLE ONLY public.placement_policy_years
    ADD CONSTRAINT placement_policy_years_pkey PRIMARY KEY (policy_id, graduation_year);

-- recruitment_rounds recruitment_rounds_pkey

ALTER TABLE ONLY public.recruitment_rounds
    ADD CONSTRAINT recruitment_rounds_pkey PRIMARY KEY (id);

-- result_corrections result_corrections_pkey

ALTER TABLE ONLY public.result_corrections
    ADD CONSTRAINT result_corrections_pkey PRIMARY KEY (id);

-- resumes resumes_pkey

ALTER TABLE ONLY public.resumes
    ADD CONSTRAINT resumes_pkey PRIMARY KEY (id);

-- round_results round_results_pkey

ALTER TABLE ONLY public.round_results
    ADD CONSTRAINT round_results_pkey PRIMARY KEY (id);

-- student_skills student_skills_pkey

ALTER TABLE ONLY public.student_skills
    ADD CONSTRAINT student_skills_pkey PRIMARY KEY (student_id, skill);

-- students students_pkey

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_pkey PRIMARY KEY (id);

-- students students_roll_number_key

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_roll_number_key UNIQUE (roll_number);

-- students students_user_id_key

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_user_id_key UNIQUE (user_id);

-- placement_drives unique_drive_booking

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT unique_drive_booking UNIQUE (booking_request_id);

-- password_reset_tokens unique_reset_token_hash

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT unique_reset_token_hash UNIQUE (token_hash);

-- resumes unique_resume_content

ALTER TABLE ONLY public.resumes
    ADD CONSTRAINT unique_resume_content UNIQUE (student_id, sha256);

-- resumes unique_resume_owner

ALTER TABLE ONLY public.resumes
    ADD CONSTRAINT unique_resume_owner UNIQUE (id, student_id);

-- resumes unique_resume_storage_key

ALTER TABLE ONLY public.resumes
    ADD CONSTRAINT unique_resume_storage_key UNIQUE (storage_key);

-- resumes unique_resume_version

ALTER TABLE ONLY public.resumes
    ADD CONSTRAINT unique_resume_version UNIQUE (student_id, version);

-- round_results unique_round_candidate

ALTER TABLE ONLY public.round_results
    ADD CONSTRAINT unique_round_candidate UNIQUE (round_id, application_id);

-- recruitment_rounds unique_round_replacement

ALTER TABLE ONLY public.recruitment_rounds
    ADD CONSTRAINT unique_round_replacement UNIQUE (replaces_round_id);

-- recruitment_rounds unique_round_sequence

ALTER TABLE ONLY public.recruitment_rounds
    ADD CONSTRAINT unique_round_sequence UNIQUE (job_id, sequence_number) DEFERRABLE INITIALLY DEFERRED;

-- applications unique_student_job

ALTER TABLE ONLY public.applications
    ADD CONSTRAINT unique_student_job UNIQUE (student_id, job_id);

-- users users_email_key

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_email_key UNIQUE (email);

-- users users_pkey

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);

-- idx_application_job

CREATE INDEX idx_application_job ON public.applications USING btree (job_id);

-- idx_application_resume

CREATE INDEX idx_application_resume ON public.applications USING btree (resume_id) WHERE (resume_id IS NOT NULL);

-- idx_audit_action

CREATE INDEX idx_audit_action ON public.audit_logs USING btree (action, occurred_at, id);

-- idx_audit_resource

CREATE INDEX idx_audit_resource ON public.audit_logs USING btree (resource_type, resource_id, occurred_at, id);

-- idx_audit_time

CREATE INDEX idx_audit_time ON public.audit_logs USING btree (occurred_at, id);

-- idx_booking_company

CREATE INDEX idx_booking_company ON public.drive_booking_requests USING btree (company_id);

-- idx_correction_result

CREATE INDEX idx_correction_result ON public.result_corrections USING btree (result_id);

-- idx_email_due

CREATE INDEX idx_email_due ON public.notification_emails USING btree (next_attempt_at, notification_id) WHERE ((status)::text = 'PENDING'::text);

-- idx_file_deletion_due

CREATE INDEX idx_file_deletion_due ON public.pending_file_deletions USING btree (delete_after);

-- idx_interview_application

CREATE INDEX idx_interview_application ON public.interviews USING btree (application_id);

-- idx_interview_round

CREATE INDEX idx_interview_round ON public.interviews USING btree (round_id, application_id) WHERE (round_id IS NOT NULL);

-- idx_interview_time

CREATE INDEX idx_interview_time ON public.interviews USING btree (scheduled_at);

-- idx_notification_unread

CREATE INDEX idx_notification_unread ON public.notifications USING btree (user_id, id) WHERE (read_at IS NULL);

-- idx_notification_user

CREATE INDEX idx_notification_user ON public.notifications USING btree (user_id, id);

-- idx_offer_application

CREATE INDEX idx_offer_application ON public.offers USING btree (application_id, id);

-- idx_offer_deadline

CREATE INDEX idx_offer_deadline ON public.offers USING btree (acceptance_deadline) WHERE ((status)::text = 'RELEASED'::text);

-- idx_result_application

CREATE INDEX idx_result_application ON public.round_results USING btree (application_id);

-- unique_active_booking_per_slot

CREATE UNIQUE INDEX unique_active_booking_per_slot ON public.drive_booking_requests USING btree (slot_id) WHERE ((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('APPROVED'::character varying)::text]));

-- unique_active_offer

CREATE UNIQUE INDEX unique_active_offer ON public.offers USING btree (application_id) WHERE ((status)::text = ANY (ARRAY[('RELEASED'::character varying)::text, ('ACCEPTED'::character varying)::text]));

-- unique_default_resume

CREATE UNIQUE INDEX unique_default_resume ON public.resumes USING btree (student_id) WHERE is_default;

-- unique_drive_per_slot

CREATE UNIQUE INDEX unique_drive_per_slot ON public.placement_drives USING btree (slot_id) WHERE ((status)::text <> 'CANCELLED'::text);

-- unique_notification

CREATE UNIQUE INDEX unique_notification ON public.notifications USING btree (user_id, type, resource_id) WHERE (NOT repeatable);

-- unique_open_round

CREATE UNIQUE INDEX unique_open_round ON public.recruitment_rounds USING btree (job_id) WHERE ((status)::text = 'OPEN'::text);

-- unique_required_skill

CREATE UNIQUE INDEX unique_required_skill ON public.job_required_skills USING btree (job_id, lower((skill)::text));

-- unique_round_name

CREATE UNIQUE INDEX unique_round_name ON public.recruitment_rounds USING btree (job_id, lower((name)::text)) WHERE ((status)::text <> 'CANCELLED'::text);

-- unique_student_skill

CREATE UNIQUE INDEX unique_student_skill ON public.student_skills USING btree (student_id, lower((skill)::text));

-- unique_unused_reset_token

CREATE UNIQUE INDEX unique_unused_reset_token ON public.password_reset_tokens USING btree (user_id) WHERE (used_at IS NULL);

-- audit_logs audit_logs_append_only

CREATE TRIGGER audit_logs_append_only BEFORE DELETE OR UPDATE OR TRUNCATE ON public.audit_logs FOR EACH STATEMENT EXECUTE FUNCTION public.refuse_audit_change();

-- applications fk_application_job

ALTER TABLE ONLY public.applications
    ADD CONSTRAINT fk_application_job FOREIGN KEY (job_id) REFERENCES public.jobs(id);

-- applications fk_application_resume

ALTER TABLE ONLY public.applications
    ADD CONSTRAINT fk_application_resume FOREIGN KEY (resume_id, student_id) REFERENCES public.resumes(id, student_id);

-- applications fk_application_student

ALTER TABLE ONLY public.applications
    ADD CONSTRAINT fk_application_student FOREIGN KEY (student_id) REFERENCES public.students(id);

-- drive_booking_requests fk_booking_company

ALTER TABLE ONLY public.drive_booking_requests
    ADD CONSTRAINT fk_booking_company FOREIGN KEY (company_id) REFERENCES public.companies(id);

-- drive_booking_requests fk_booking_reviewer

ALTER TABLE ONLY public.drive_booking_requests
    ADD CONSTRAINT fk_booking_reviewer FOREIGN KEY (reviewed_by) REFERENCES public.users(id);

-- drive_booking_requests fk_booking_slot

ALTER TABLE ONLY public.drive_booking_requests
    ADD CONSTRAINT fk_booking_slot FOREIGN KEY (slot_id) REFERENCES public.drive_slots(id);

-- companies fk_company_user

ALTER TABLE ONLY public.companies
    ADD CONSTRAINT fk_company_user FOREIGN KEY (user_id) REFERENCES public.users(id);

-- result_corrections fk_correction_result

ALTER TABLE ONLY public.result_corrections
    ADD CONSTRAINT fk_correction_result FOREIGN KEY (result_id) REFERENCES public.round_results(id) ON DELETE CASCADE;

-- placement_drives fk_drive_booking

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT fk_drive_booking FOREIGN KEY (booking_request_id) REFERENCES public.drive_booking_requests(id);

-- placement_drives fk_drive_company

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT fk_drive_company FOREIGN KEY (company_id) REFERENCES public.companies(id);

-- placement_drives fk_drive_slot

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT fk_drive_slot FOREIGN KEY (slot_id) REFERENCES public.drive_slots(id);

-- job_eligible_branches fk_eligible_branch

ALTER TABLE ONLY public.job_eligible_branches
    ADD CONSTRAINT fk_eligible_branch FOREIGN KEY (branch_code) REFERENCES public.branches(code);

-- job_eligible_branches fk_eligible_branch_job

ALTER TABLE ONLY public.job_eligible_branches
    ADD CONSTRAINT fk_eligible_branch_job FOREIGN KEY (job_id) REFERENCES public.jobs(id);

-- notification_emails fk_email_notification

ALTER TABLE ONLY public.notification_emails
    ADD CONSTRAINT fk_email_notification FOREIGN KEY (notification_id) REFERENCES public.notifications(id) ON DELETE CASCADE;

-- job_graduation_years fk_graduation_year_job

ALTER TABLE ONLY public.job_graduation_years
    ADD CONSTRAINT fk_graduation_year_job FOREIGN KEY (job_id) REFERENCES public.jobs(id);

-- interviews fk_interview_application

ALTER TABLE ONLY public.interviews
    ADD CONSTRAINT fk_interview_application FOREIGN KEY (application_id) REFERENCES public.applications(id);

-- interviews fk_interview_round

ALTER TABLE ONLY public.interviews
    ADD CONSTRAINT fk_interview_round FOREIGN KEY (round_id, application_id) REFERENCES public.round_results(round_id, application_id);

-- jobs fk_job_company

ALTER TABLE ONLY public.jobs
    ADD CONSTRAINT fk_job_company FOREIGN KEY (company_id) REFERENCES public.companies(id);

-- jobs fk_job_drive

ALTER TABLE ONLY public.jobs
    ADD CONSTRAINT fk_job_drive FOREIGN KEY (drive_id) REFERENCES public.placement_drives(id);

-- notifications fk_notification_user

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;

-- offers fk_offer_application

ALTER TABLE ONLY public.offers
    ADD CONSTRAINT fk_offer_application FOREIGN KEY (application_id) REFERENCES public.applications(id);

-- placement_policies fk_policy_editor

ALTER TABLE ONLY public.placement_policies
    ADD CONSTRAINT fk_policy_editor FOREIGN KEY (updated_by) REFERENCES public.users(id);

-- placement_policy_years fk_policy_year

ALTER TABLE ONLY public.placement_policy_years
    ADD CONSTRAINT fk_policy_year FOREIGN KEY (policy_id) REFERENCES public.placement_policies(id);

-- job_required_skills fk_required_skill_job

ALTER TABLE ONLY public.job_required_skills
    ADD CONSTRAINT fk_required_skill_job FOREIGN KEY (job_id) REFERENCES public.jobs(id);

-- password_reset_tokens fk_reset_token_user

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT fk_reset_token_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;

-- round_results fk_result_application

ALTER TABLE ONLY public.round_results
    ADD CONSTRAINT fk_result_application FOREIGN KEY (application_id) REFERENCES public.applications(id) ON DELETE CASCADE;

-- round_results fk_result_round

ALTER TABLE ONLY public.round_results
    ADD CONSTRAINT fk_result_round FOREIGN KEY (round_id) REFERENCES public.recruitment_rounds(id) ON DELETE CASCADE;

-- resumes fk_resume_student

ALTER TABLE ONLY public.resumes
    ADD CONSTRAINT fk_resume_student FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;

-- recruitment_rounds fk_round_job

ALTER TABLE ONLY public.recruitment_rounds
    ADD CONSTRAINT fk_round_job FOREIGN KEY (job_id) REFERENCES public.jobs(id) ON DELETE CASCADE;

-- recruitment_rounds fk_round_replaces

ALTER TABLE ONLY public.recruitment_rounds
    ADD CONSTRAINT fk_round_replaces FOREIGN KEY (replaces_round_id) REFERENCES public.recruitment_rounds(id);

-- student_skills fk_skill_student

ALTER TABLE ONLY public.student_skills
    ADD CONSTRAINT fk_skill_student FOREIGN KEY (student_id) REFERENCES public.students(id);

-- drive_slots fk_slot_creator

ALTER TABLE ONLY public.drive_slots
    ADD CONSTRAINT fk_slot_creator FOREIGN KEY (created_by) REFERENCES public.users(id);

-- students fk_student_branch

ALTER TABLE ONLY public.students
    ADD CONSTRAINT fk_student_branch FOREIGN KEY (branch_code) REFERENCES public.branches(code);

-- students fk_student_reviewer

ALTER TABLE ONLY public.students
    ADD CONSTRAINT fk_student_reviewer FOREIGN KEY (reviewed_by) REFERENCES public.users(id);

-- students fk_student_user

ALTER TABLE ONLY public.students
    ADD CONSTRAINT fk_student_user FOREIGN KEY (user_id) REFERENCES public.users(id);

-- Reference data: the standard branches from migration 004.
INSERT INTO public.branches (code, name) VALUES ('AIML', 'Artificial Intelligence and Machine Learning');
INSERT INTO public.branches (code, name) VALUES ('CHEM', 'Chemical Engineering');
INSERT INTO public.branches (code, name) VALUES ('CIVIL', 'Civil Engineering');
INSERT INTO public.branches (code, name) VALUES ('CSE', 'Computer Science and Engineering');
INSERT INTO public.branches (code, name) VALUES ('ECE', 'Electronics and Communication Engineering');
INSERT INTO public.branches (code, name) VALUES ('EEE', 'Electrical and Electronics Engineering');
INSERT INTO public.branches (code, name) VALUES ('IT', 'Information Technology');
INSERT INTO public.branches (code, name) VALUES ('MECH', 'Mechanical Engineering');
INSERT INTO public.branches (code, name) VALUES ('MME', 'Metallurgical and Materials Engineering');

-- The one placement policy, with the default values from migration 011.
INSERT INTO public.placement_policies (id, placement_starts_at, placed_students, verification_required, version)
VALUES (1, 'SELECTION', 'NO_JOBS', TRUE, 0);
