-- V5: why an application was rejected, by whom and when. Only the company that owns the job and the TPO see this.
--
-- All three columns may be empty: applications rejected before this version may have no recorded reason, and the
-- previous version of the backend must be able to reject while this one is being deployed. The backend asks for
-- a reason.

ALTER TABLE public.applications
    ADD COLUMN rejection_reason character varying(500),
    ADD COLUMN rejected_by bigint,
    ADD COLUMN rejected_at timestamp without time zone,
    ADD CONSTRAINT applications_rejected_by_fkey FOREIGN KEY (rejected_by) REFERENCES public.users (id),
    ADD CONSTRAINT chk_application_rejection CHECK (
        (rejected_by IS NULL) = (rejected_at IS NULL) AND (rejection_reason IS NULL OR rejected_at IS NOT NULL)
    );

-- Copies what the audit log knows about older rejections: the person and the time, and the reason if a round
-- caused it. Nothing is invented: without a record the columns stay empty. No other column changes.
UPDATE public.applications a
SET rejected_by = r.actor_id, rejected_at = r.occurred_at, rejection_reason = r.reason
FROM (
    SELECT DISTINCT ON (l.resource_id) l.resource_id, l.actor_id, l.occurred_at, l.new_state ->> 'reason' AS reason
    FROM public.audit_logs l
    WHERE l.resource_type = 'APPLICATION' AND l.action = 'APPLICATION_REJECTED'
    ORDER BY l.resource_id, l.id DESC
) r
WHERE a.id = r.resource_id AND a.status = 'REJECTED' AND EXISTS (SELECT 1 FROM public.users u WHERE u.id = r.actor_id);
