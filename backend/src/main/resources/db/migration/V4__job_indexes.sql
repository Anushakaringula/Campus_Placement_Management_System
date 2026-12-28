-- V4: two indexes for foreign keys that are searched often. No row changes.
--
-- Almost every page of a company and the statistics per company look for the jobs of one company, and the pages
-- and statistics of drives look for the jobs of one drive. Without an index each of these reads the whole table,
-- and the statistics do that once per company or drive.
-- The other foreign keys without an index are listed with the reason in SchemaRulesApiTest.

CREATE INDEX idx_job_company ON public.jobs (company_id);
CREATE INDEX idx_job_drive ON public.jobs (drive_id) WHERE drive_id IS NOT NULL;
