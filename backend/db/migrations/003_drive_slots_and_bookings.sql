-- 003: drive slots and company booking requests
--
-- Run once, BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/003_drive_slots_and_bookings.sql
--
-- It adds two tables and five empty columns on placement_drives. No existing row changes.
-- Everything is in one transaction, so if any step fails nothing changes.
--
-- All times are local time in India, like interviews.scheduled_at.

BEGIN;

CREATE TABLE drive_slots (
    id           BIGINT GENERATED ALWAYS AS IDENTITY,
    start_at     TIMESTAMP   NOT NULL,
    end_at       TIMESTAMP   NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    created_by   BIGINT      NOT NULL,
    notes        VARCHAR(500),
    block_reason VARCHAR(255),
    created_at   TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT drive_slots_pkey PRIMARY KEY (id),
    CONSTRAINT fk_slot_creator FOREIGN KEY (created_by) REFERENCES users(id),
    CONSTRAINT chk_slot_status CHECK (status IN ('AVAILABLE', 'RESERVED', 'BOOKED', 'BLOCKED')),
    CONSTRAINT chk_slot_times CHECK (end_at > start_at AND start_at::date = end_at::date),
    CONSTRAINT chk_slot_block_reason CHECK ((status = 'BLOCKED') = (block_reason IS NOT NULL)),

    -- No two slots may share any time, whatever their status. '[)' includes the start but
    -- not the end, so 09:00-13:00 and 13:00-17:00 may both exist.
    CONSTRAINT no_overlapping_slots
        EXCLUDE USING gist (tsrange(start_at, end_at, '[)') WITH &&)
);

CREATE TABLE drive_booking_requests (
    id                          BIGINT GENERATED ALWAYS AS IDENTITY,
    slot_id                     BIGINT       NOT NULL,
    company_id                  BIGINT       NOT NULL,
    -- The time that was asked for. A released slot can be edited later, and a confirmed
    -- drive can be moved, but this history stays the same.
    requested_start_at          TIMESTAMP    NOT NULL,
    requested_end_at            TIMESTAMP    NOT NULL,
    drive_title                 VARCHAR(150) NOT NULL,
    mode                        VARCHAR(20)  NOT NULL,
    expected_participants       INTEGER      NOT NULL,
    registration_deadline       DATE         NOT NULL,
    recruitment_rounds          VARCHAR(2000) NOT NULL,
    infrastructure_requirements VARCHAR(2000),
    additional_notes            VARCHAR(2000),
    status                      VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    rejection_reason            VARCHAR(500),
    reviewed_by                 BIGINT,
    requested_at                TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at                 TIMESTAMP,

    CONSTRAINT drive_booking_requests_pkey PRIMARY KEY (id),
    CONSTRAINT fk_booking_slot FOREIGN KEY (slot_id) REFERENCES drive_slots(id),
    CONSTRAINT fk_booking_company FOREIGN KEY (company_id) REFERENCES companies(id),
    CONSTRAINT fk_booking_reviewer FOREIGN KEY (reviewed_by) REFERENCES users(id),
    CONSTRAINT chk_booking_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT chk_booking_mode CHECK (mode IN ('ONLINE', 'OFFLINE', 'HYBRID')),
    CONSTRAINT chk_booking_participants CHECK (expected_participants > 0),
    CONSTRAINT chk_booking_times CHECK (requested_end_at > requested_start_at),
    CONSTRAINT chk_booking_rejection CHECK ((status = 'REJECTED') = (rejection_reason IS NOT NULL)),

    -- Reviewed exactly when approved or rejected. A cancelled request may have been approved before.
    CONSTRAINT chk_booking_review CHECK (
        (reviewed_by IS NULL) = (reviewed_at IS NULL)
        AND (status <> 'PENDING' OR reviewed_at IS NULL)
        AND (status NOT IN ('APPROVED', 'REJECTED') OR reviewed_at IS NOT NULL)
    )
);

-- At most one active request per slot. Rejected and cancelled ones stay as history.
CREATE UNIQUE INDEX unique_active_booking_per_slot
    ON drive_booking_requests (slot_id)
    WHERE status IN ('PENDING', 'APPROVED');

CREATE INDEX idx_booking_company ON drive_booking_requests (company_id);

-- Existing drives keep NULL in all five columns. No time is invented for them.
ALTER TABLE placement_drives
    ADD COLUMN title              VARCHAR(150),
    ADD COLUMN slot_id            BIGINT,
    ADD COLUMN booking_request_id BIGINT,
    ADD COLUMN start_at           TIMESTAMP,
    ADD COLUMN end_at             TIMESTAMP,

    ADD CONSTRAINT fk_drive_slot FOREIGN KEY (slot_id) REFERENCES drive_slots(id),
    ADD CONSTRAINT fk_drive_booking FOREIGN KEY (booking_request_id) REFERENCES drive_booking_requests(id),
    ADD CONSTRAINT unique_drive_booking UNIQUE (booking_request_id),

    -- A drive has a slot with both times, or none of the three.
    ADD CONSTRAINT chk_drive_schedule CHECK (
        num_nulls(slot_id, start_at, end_at) = 3
        OR (num_nulls(slot_id, start_at, end_at) = 0
            AND end_at > start_at AND drive_date = start_at::date)
    ),

    -- Two active drives can never overlap.
    ADD CONSTRAINT no_overlapping_drives
        EXCLUDE USING gist (tsrange(start_at, end_at, '[)') WITH &&)
        WHERE (status IN ('SCHEDULED', 'ONGOING') AND start_at IS NOT NULL),

    -- NOT VALID: older active drives without a slot are accepted as they are, but every new
    -- or changed row is checked. So an old drive needs a slot before it can be edited or
    -- started. It can still be cancelled or completed.
    ADD CONSTRAINT chk_active_drive_has_slot CHECK (
        slot_id IS NOT NULL OR status IN ('COMPLETED', 'CANCELLED')
    ) NOT VALID;

-- One drive per slot. A cancelled drive gives its slot back but still remembers it.
CREATE UNIQUE INDEX unique_drive_per_slot
    ON placement_drives (slot_id)
    WHERE status <> 'CANCELLED';

COMMIT;

-- Check the result:
--   \d drive_slots
--   \d drive_booking_requests
--   \d placement_drives
--
-- Older active drives that still need a slot (assign one with "Assign slot" on the drive's page):
--   SELECT id, company_id, drive_date, status FROM placement_drives
--   WHERE slot_id IS NULL AND status IN ('SCHEDULED', 'ONGOING') ORDER BY drive_date;
--
-- To undo it. This deletes every slot and booking request, and the drives lose their times:
--   BEGIN;
--   ALTER TABLE placement_drives DROP CONSTRAINT no_overlapping_drives;
--   ALTER TABLE placement_drives DROP COLUMN title, DROP COLUMN slot_id,
--       DROP COLUMN booking_request_id, DROP COLUMN start_at, DROP COLUMN end_at;
--   DROP TABLE drive_booking_requests;
--   DROP TABLE drive_slots;
--   COMMIT;
