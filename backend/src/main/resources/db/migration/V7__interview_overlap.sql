-- V7: how long an interview takes, and the rule that one student never has two scheduled interviews at the same
-- time, whichever companies invite them.
--
-- Existing interviews count as 60 minutes, as in the calendar until now. If two of them overlap, this migration
-- stops with their ids and changes nothing. Move, complete or cancel one of them, then run it again.

ALTER TABLE public.interviews
    ADD COLUMN duration_minutes integer DEFAULT 60 NOT NULL,
    -- A copy of the application's student, because a constraint can only use columns of its own table.
    ADD COLUMN student_id bigint,
    ADD CONSTRAINT chk_interview_duration CHECK (duration_minutes BETWEEN 15 AND 480);

UPDATE public.interviews i SET student_id = a.student_id FROM public.applications a WHERE a.id = i.application_id;

-- The database fills the copy itself, so it is always right, also for the previous version of the backend.
CREATE FUNCTION public.set_interview_student() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT student_id INTO NEW.student_id FROM public.applications WHERE id = NEW.application_id;
    RETURN NEW;
END $$;

CREATE TRIGGER interview_student BEFORE INSERT OR UPDATE OF application_id, student_id ON public.interviews
    FOR EACH ROW EXECUTE FUNCTION public.set_interview_student();

DO $$
DECLARE
    pairs text;
BEGIN
    SELECT string_agg(x.id || ' and ' || y.id, ', ' ORDER BY x.id, y.id) INTO pairs
    FROM public.interviews x JOIN public.interviews y ON y.student_id = x.student_id AND y.id > x.id
    WHERE x.status = 'SCHEDULED' AND y.status = 'SCHEDULED'
      AND x.scheduled_at < y.scheduled_at + interval '60 minutes'
      AND y.scheduled_at < x.scheduled_at + interval '60 minutes';
    IF pairs IS NOT NULL THEN
        RAISE EXCEPTION 'Interviews of the same student overlap: %. Nothing was changed', pairs
            USING HINT = 'Move, complete or cancel one interview of each pair, then migrate again';
    END IF;
END $$;

-- Half open: an interview may start when the other one ends. The number range stands for one student and needs no
-- extension.
ALTER TABLE public.interviews
    ALTER COLUMN student_id SET NOT NULL,
    ADD CONSTRAINT no_overlapping_interviews EXCLUDE USING gist (
        int8range(student_id, student_id, '[]') WITH &&,
        tsrange(scheduled_at, scheduled_at + duration_minutes * interval '1 minute', '[)') WITH &&
    ) WHERE (status = 'SCHEDULED');
