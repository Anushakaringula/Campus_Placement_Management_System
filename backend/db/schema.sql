-- Structure of the campus_placement database (no data). Exported with pg_dump --schema-only.
-- Load it into an EMPTY database only; the running application never executes this file.
--
-- PostgreSQL database dump
--

\restrict j9Jd6FoZOUNeZaVGd5KfQzTWkuBPQLP2qf9WtF93xhhLhRYz0cXoLmKcFFz3q0w

-- Dumped from database version 14.25 (Ubuntu 14.25-0ubuntu0.22.04.2)
-- Dumped by pg_dump version 14.25 (Ubuntu 14.25-0ubuntu0.22.04.2)

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: applications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.applications (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    job_id bigint NOT NULL,
    applied_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    status character varying(30) DEFAULT 'APPLIED'::character varying,
    resume_url character varying(255)
);


--
-- Name: applications_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.applications ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.applications_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: companies; Type: TABLE; Schema: public; Owner: -
--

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


--
-- Name: companies_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.companies ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.companies_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: drive_booking_requests; Type: TABLE; Schema: public; Owner: -
--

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
    CONSTRAINT chk_booking_mode CHECK (((mode)::text = ANY ((ARRAY['ONLINE'::character varying, 'OFFLINE'::character varying, 'HYBRID'::character varying])::text[]))),
    CONSTRAINT chk_booking_participants CHECK ((expected_participants > 0)),
    CONSTRAINT chk_booking_rejection CHECK ((((status)::text = 'REJECTED'::text) = (rejection_reason IS NOT NULL))),
    CONSTRAINT chk_booking_review CHECK ((((reviewed_by IS NULL) = (reviewed_at IS NULL)) AND (((status)::text <> 'PENDING'::text) OR (reviewed_at IS NULL)) AND (((status)::text <> ALL ((ARRAY['APPROVED'::character varying, 'REJECTED'::character varying])::text[])) OR (reviewed_at IS NOT NULL)))),
    CONSTRAINT chk_booking_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying, 'CANCELLED'::character varying])::text[]))),
    CONSTRAINT chk_booking_times CHECK ((requested_end_at > requested_start_at))
);


--
-- Name: drive_booking_requests_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.drive_booking_requests ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.drive_booking_requests_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: drive_slots; Type: TABLE; Schema: public; Owner: -
--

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
    CONSTRAINT chk_slot_status CHECK (((status)::text = ANY ((ARRAY['AVAILABLE'::character varying, 'RESERVED'::character varying, 'BOOKED'::character varying, 'BLOCKED'::character varying])::text[]))),
    CONSTRAINT chk_slot_times CHECK (((end_at > start_at) AND ((start_at)::date = (end_at)::date)))
);


--
-- Name: drive_slots_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.drive_slots ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.drive_slots_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: interviews; Type: TABLE; Schema: public; Owner: -
--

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
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: interviews_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.interviews ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.interviews_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: jobs; Type: TABLE; Schema: public; Owner: -
--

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
    drive_id bigint
);


--
-- Name: jobs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.jobs ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.jobs_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: password_reset_tokens; Type: TABLE; Schema: public; Owner: -
--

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


--
-- Name: password_reset_tokens_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.password_reset_tokens ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.password_reset_tokens_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: placement_drives; Type: TABLE; Schema: public; Owner: -
--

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


--
-- Name: placement_drives_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.placement_drives ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.placement_drives_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: students; Type: TABLE; Schema: public; Owner: -
--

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
    CONSTRAINT chk_student_review_details CHECK (((((verification_status)::text = 'PENDING'::text) AND (reviewed_at IS NULL) AND (reviewed_by IS NULL) AND (rejection_reason IS NULL)) OR (((verification_status)::text = 'VERIFIED'::text) AND (reviewed_at IS NOT NULL) AND (reviewed_by IS NOT NULL) AND (rejection_reason IS NULL)) OR (((verification_status)::text = 'REJECTED'::text) AND (reviewed_at IS NOT NULL) AND (reviewed_by IS NOT NULL) AND (rejection_reason IS NOT NULL) AND (btrim((rejection_reason)::text) <> ''::text)))),
    CONSTRAINT chk_student_verification_status CHECK (((verification_status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('VERIFIED'::character varying)::text, ('REJECTED'::character varying)::text])))
);


--
-- Name: students_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.students ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.students_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users (
    id bigint NOT NULL,
    name character varying(100) NOT NULL,
    email character varying(150) NOT NULL,
    password character varying(255) NOT NULL,
    role character varying(20) NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: users_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.users ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.users_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: applications applications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.applications
    ADD CONSTRAINT applications_pkey PRIMARY KEY (id);


--
-- Name: placement_drives chk_active_drive_has_slot; Type: CHECK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE public.placement_drives
    ADD CONSTRAINT chk_active_drive_has_slot CHECK (((slot_id IS NOT NULL) OR ((status)::text = ANY ((ARRAY['COMPLETED'::character varying, 'CANCELLED'::character varying])::text[])))) NOT VALID;


--
-- Name: companies companies_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.companies
    ADD CONSTRAINT companies_pkey PRIMARY KEY (id);


--
-- Name: companies companies_user_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.companies
    ADD CONSTRAINT companies_user_id_key UNIQUE (user_id);


--
-- Name: drive_booking_requests drive_booking_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.drive_booking_requests
    ADD CONSTRAINT drive_booking_requests_pkey PRIMARY KEY (id);


--
-- Name: drive_slots drive_slots_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.drive_slots
    ADD CONSTRAINT drive_slots_pkey PRIMARY KEY (id);


--
-- Name: interviews interviews_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.interviews
    ADD CONSTRAINT interviews_pkey PRIMARY KEY (id);


--
-- Name: jobs jobs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.jobs
    ADD CONSTRAINT jobs_pkey PRIMARY KEY (id);


--
-- Name: placement_drives no_overlapping_drives; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT no_overlapping_drives EXCLUDE USING gist (tsrange(start_at, end_at, '[)'::text) WITH &&) WHERE ((((status)::text = ANY ((ARRAY['SCHEDULED'::character varying, 'ONGOING'::character varying])::text[])) AND (start_at IS NOT NULL)));


--
-- Name: drive_slots no_overlapping_slots; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.drive_slots
    ADD CONSTRAINT no_overlapping_slots EXCLUDE USING gist (tsrange(start_at, end_at, '[)'::text) WITH &&);


--
-- Name: password_reset_tokens password_reset_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_pkey PRIMARY KEY (id);


--
-- Name: placement_drives placement_drives_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT placement_drives_pkey PRIMARY KEY (id);


--
-- Name: students students_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_pkey PRIMARY KEY (id);


--
-- Name: students students_roll_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_roll_number_key UNIQUE (roll_number);


--
-- Name: students students_user_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_user_id_key UNIQUE (user_id);


--
-- Name: placement_drives unique_drive_booking; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT unique_drive_booking UNIQUE (booking_request_id);


--
-- Name: password_reset_tokens unique_reset_token_hash; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT unique_reset_token_hash UNIQUE (token_hash);


--
-- Name: applications unique_student_job; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.applications
    ADD CONSTRAINT unique_student_job UNIQUE (student_id, job_id);


--
-- Name: users users_email_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_email_key UNIQUE (email);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);


--
-- Name: idx_booking_company; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_booking_company ON public.drive_booking_requests USING btree (company_id);


--
-- Name: unique_active_booking_per_slot; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX unique_active_booking_per_slot ON public.drive_booking_requests USING btree (slot_id) WHERE ((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying])::text[]));


--
-- Name: unique_drive_per_slot; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX unique_drive_per_slot ON public.placement_drives USING btree (slot_id) WHERE ((status)::text <> 'CANCELLED'::text);


--
-- Name: unique_unused_reset_token; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX unique_unused_reset_token ON public.password_reset_tokens USING btree (user_id) WHERE (used_at IS NULL);


--
-- Name: applications fk_application_job; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.applications
    ADD CONSTRAINT fk_application_job FOREIGN KEY (job_id) REFERENCES public.jobs(id);


--
-- Name: applications fk_application_student; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.applications
    ADD CONSTRAINT fk_application_student FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: drive_booking_requests fk_booking_company; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.drive_booking_requests
    ADD CONSTRAINT fk_booking_company FOREIGN KEY (company_id) REFERENCES public.companies(id);


--
-- Name: drive_booking_requests fk_booking_reviewer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.drive_booking_requests
    ADD CONSTRAINT fk_booking_reviewer FOREIGN KEY (reviewed_by) REFERENCES public.users(id);


--
-- Name: drive_booking_requests fk_booking_slot; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.drive_booking_requests
    ADD CONSTRAINT fk_booking_slot FOREIGN KEY (slot_id) REFERENCES public.drive_slots(id);


--
-- Name: companies fk_company_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.companies
    ADD CONSTRAINT fk_company_user FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: placement_drives fk_drive_booking; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT fk_drive_booking FOREIGN KEY (booking_request_id) REFERENCES public.drive_booking_requests(id);


--
-- Name: placement_drives fk_drive_company; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT fk_drive_company FOREIGN KEY (company_id) REFERENCES public.companies(id);


--
-- Name: placement_drives fk_drive_slot; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.placement_drives
    ADD CONSTRAINT fk_drive_slot FOREIGN KEY (slot_id) REFERENCES public.drive_slots(id);


--
-- Name: interviews fk_interview_application; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.interviews
    ADD CONSTRAINT fk_interview_application FOREIGN KEY (application_id) REFERENCES public.applications(id);


--
-- Name: jobs fk_job_company; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.jobs
    ADD CONSTRAINT fk_job_company FOREIGN KEY (company_id) REFERENCES public.companies(id);


--
-- Name: jobs fk_job_drive; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.jobs
    ADD CONSTRAINT fk_job_drive FOREIGN KEY (drive_id) REFERENCES public.placement_drives(id);


--
-- Name: password_reset_tokens fk_reset_token_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_tokens
    ADD CONSTRAINT fk_reset_token_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: drive_slots fk_slot_creator; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.drive_slots
    ADD CONSTRAINT fk_slot_creator FOREIGN KEY (created_by) REFERENCES public.users(id);


--
-- Name: students fk_student_reviewer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT fk_student_reviewer FOREIGN KEY (reviewed_by) REFERENCES public.users(id);


--
-- Name: students fk_student_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT fk_student_user FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- PostgreSQL database dump complete
--

\unrestrict j9Jd6FoZOUNeZaVGd5KfQzTWkuBPQLP2qf9WtF93xhhLhRYz0cXoLmKcFFz3q0w

