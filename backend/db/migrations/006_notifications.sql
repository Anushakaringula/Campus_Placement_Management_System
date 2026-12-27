-- 006: notifications and their emails
--
-- Run once, BEFORE starting the new backend version:
--   psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/006_notifications.sql
--
-- It adds two tables and their indexes. No existing table or row changes.
-- Everything is in one transaction, so if any step fails nothing changes.
-- Both tables start empty: nobody is notified about earlier events.

BEGIN;

CREATE TABLE notifications (
    id          BIGINT GENERATED ALWAYS AS IDENTITY,
    user_id     BIGINT        NOT NULL,
    -- A value of the Java enum NotificationType. No CHECK, so a new module needs no migration.
    type        VARCHAR(50)   NOT NULL,
    title       VARCHAR(150)  NOT NULL,
    message     VARCHAR(1000) NOT NULL,
    -- The record to open. The type decides which page that is.
    resource_id BIGINT        NOT NULL,
    -- FALSE for an event that can happen only once for a record, such as a selection.
    repeatable  BOOLEAN       NOT NULL,
    -- Local time in India, like the other timestamps.
    created_at  TIMESTAMP     NOT NULL,
    read_at     TIMESTAMP,

    CONSTRAINT notifications_pkey PRIMARY KEY (id),
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- One user's list, newest first.
CREATE INDEX idx_notification_user ON notifications (user_id, id);

-- The unread count and list. It contains only unread rows, so it stays small.
CREATE INDEX idx_notification_unread ON notifications (user_id, id) WHERE read_at IS NULL;

-- The final guard against telling somebody twice about the same event.
CREATE UNIQUE INDEX unique_notification ON notifications (user_id, type, resource_id) WHERE NOT repeatable;

-- Emails still to be sent (an "outbox"). A row is saved together with its notification, and a
-- background task sends it after the commit. The retry state is here, so it survives a restart.
CREATE TABLE notification_emails (
    notification_id BIGINT      NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    attempts        INTEGER     NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP   NOT NULL,
    sent_at         TIMESTAMP,
    -- Only the kind of error, because mail errors can contain addresses.
    last_error      VARCHAR(100),

    CONSTRAINT notification_emails_pkey PRIMARY KEY (notification_id),
    CONSTRAINT fk_email_notification FOREIGN KEY (notification_id) REFERENCES notifications(id) ON DELETE CASCADE,
    CONSTRAINT chk_email_status CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    CONSTRAINT chk_email_attempts CHECK (attempts >= 0),
    CONSTRAINT chk_email_sent CHECK ((status = 'SENT') = (sent_at IS NOT NULL))
);

CREATE INDEX idx_email_due ON notification_emails (next_attempt_at, notification_id) WHERE status = 'PENDING';

COMMIT;

-- Check the result:
--   \d notifications
--   \d notification_emails
--
-- Emails that could not be sent after every attempt:
--   SELECT notification_id, attempts, last_error FROM notification_emails WHERE status = 'FAILED';
--
-- To undo it. This deletes every notification:
--   BEGIN;
--   DROP TABLE notification_emails;
--   DROP TABLE notifications;
--   COMMIT;
