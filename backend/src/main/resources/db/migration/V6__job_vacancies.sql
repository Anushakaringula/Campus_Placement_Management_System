-- V6: how many people a job is for. Limits the offers that can be waiting or accepted at the same time.
--
-- Empty for every existing job, because nobody knows the number except the company. The backend refuses new
-- offers for such a job until the company sets it. Existing offers are not touched.

ALTER TABLE public.jobs
    ADD COLUMN vacancies integer,
    ADD CONSTRAINT chk_job_vacancies CHECK (vacancies BETWEEN 1 AND 10000);
