-- 007: uploaded resumes
--
-- Run once, BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/007_resumes.sql
--
-- It adds two empty tables and one new column each to students and applications.
-- No saved value changes. Applications with a resume link keep it.
-- Everything is in one transaction, so if any step fails nothing changes.

BEGIN;

-- What is known about each file. The files themselves are not in the database.
CREATE TABLE resumes (
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    student_id  BIGINT       NOT NULL,
    -- 1, 2, 3 ... for each student. A number is never used again, even after a deletion.
    version     INTEGER      NOT NULL,
    -- Only for showing and downloading. It is never used as a path.
    file_name   VARCHAR(150) NOT NULL,
    size_bytes  BIGINT       NOT NULL,
    -- A fingerprint of the content, to notice the same file uploaded twice.
    sha256      CHAR(64)     NOT NULL,
    -- Where FileStorage keeps the file. Random, and never sent to a browser.
    storage_key VARCHAR(100) NOT NULL,
    is_default  BOOLEAN      NOT NULL,
    -- Local time in India, like the other timestamps.
    uploaded_at TIMESTAMP    NOT NULL,

    CONSTRAINT resumes_pkey PRIMARY KEY (id),
    CONSTRAINT fk_resume_student FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE,
    CONSTRAINT unique_resume_version UNIQUE (student_id, version),
    CONSTRAINT unique_resume_content UNIQUE (student_id, sha256),
    CONSTRAINT unique_resume_storage_key UNIQUE (storage_key),
    -- Always true for a primary key, but the foreign key of applications needs it.
    CONSTRAINT unique_resume_owner UNIQUE (id, student_id),
    CONSTRAINT chk_resume_version CHECK (version > 0),
    CONSTRAINT chk_resume_size CHECK (size_bytes > 0)
);

-- At most one default for each student.
CREATE UNIQUE INDEX unique_default_resume ON resumes (student_id) WHERE is_default;

-- The last version number given out.
ALTER TABLE students ADD COLUMN last_resume_version INTEGER NOT NULL DEFAULT 0;

-- The exact version that was submitted. Empty for a link, or for no resume.
ALTER TABLE applications ADD COLUMN resume_id BIGINT;

-- Two columns, so the resume always belongs to the student who applied.
-- There is no ON DELETE, so a submitted resume cannot be deleted.
ALTER TABLE applications ADD CONSTRAINT fk_application_resume
    FOREIGN KEY (resume_id, student_id) REFERENCES resumes (id, student_id);

ALTER TABLE applications ADD CONSTRAINT chk_application_one_resume
    CHECK (resume_id IS NULL OR resume_url IS NULL);

CREATE INDEX idx_application_resume ON applications (resume_id) WHERE resume_id IS NOT NULL;

-- Files that have to be deleted from the storage. An upload is written here first and removed when it
-- is complete, so a crash in between leaves no forgotten file.
CREATE TABLE pending_file_deletions (
    storage_key  VARCHAR(100) NOT NULL,
    delete_after TIMESTAMP    NOT NULL,

    CONSTRAINT pending_file_deletions_pkey PRIMARY KEY (storage_key)
);

CREATE INDEX idx_file_deletion_due ON pending_file_deletions (delete_after);

COMMIT;


-- To undo (this forgets every uploaded resume; the files stay in the storage folder):
--   BEGIN;
--   ALTER TABLE applications DROP COLUMN resume_id;
--   ALTER TABLE students DROP COLUMN last_resume_version;
--   DROP TABLE pending_file_deletions;
--   DROP TABLE resumes;
--   COMMIT;
