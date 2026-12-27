# Feature 3: Notification center

Students, companies and the placement office are told inside the application when something important happens to
their records. For the most important events they also get an email.

## 1. What it does

| Event | Who is told | Email |
| --- | --- | --- |
| Profile submitted for verification, or submitted again | Every TPO user | |
| Profile verified | Student | |
| Profile returned for correction, with the reason | Student | Yes |
| Job published | Every student who could apply right now | |
| Application submitted or withdrawn | Company | |
| Shortlisted, not successful | Student | |
| Selected | Student | Yes |
| Interview scheduled, changed or cancelled | Student | Yes |
| Recruitment round opened, changed or cancelled, or its results published | Candidates of the round | |
| Published round result corrected | The student | Yes |
| Offer released or revoked | Student | Yes |
| Offer accepted or declined | Company | |
| Offer expired without an answer | Student and company | |
| Placement policy changed | Students for whom it makes a difference now | |
| Booking requested or cancelled by the company | Every TPO user | |
| Booking approved or rejected | Company | Yes |
| Drive created by the TPO without a request | Company | Yes |
| Drive rescheduled, moved to another venue, or cancelled | Company | Yes |
| | Students with an active or successful application in the drive | |

Nobody is notified about their own action.

**In the browser:** a bell in the header with the number of unread notifications, a list of the six newest ones, and a
history page at `/notifications` with an "Unread only" filter and pages. Opening a notification goes to the record and marks it
as read. Notifications can also be marked as read one at a time or all at once. The number is updated every 30 seconds.

**Why applicants get no email about a drive:** one drive can have hundreds of applicants, and a normal Gmail account can
only send a limited number of emails per day. To change it, replace `IN_APP_ONLY` with `EMAIL` for the three
`APPLIED_DRIVE_...` values in `NotificationType`.

## 2. Database (migration 006)

Two new, empty tables. No existing table changes.

**`notifications`**: what a user sees

| Column | Meaning |
| --- | --- |
| `user_id` | The recipient |
| `type` | For example `INTERVIEW_SCHEDULED`. Decides the page it opens |
| `title`, `message` | The finished text, as it was at that moment |
| `resource_id` | The record it is about |
| `repeatable` | Whether the same event can happen again for the same record |
| `created_at`, `read_at` | Local time in India. `read_at` is empty while it is unread |

**`notification_emails`**: the emails that still have to be sent, and what happened to them

| Column | Meaning |
| --- | --- |
| `notification_id` | Primary key and foreign key, so a notification has at most one email |
| `status` | `PENDING`, `SENT` or `FAILED` |
| `attempts`, `next_attempt_at` | How often it was tried, and when to try next |
| `sent_at`, `last_error` | The result. The error is only a kind, such as `MailSendException`, never an address |

| Index | Used for |
| --- | --- |
| `idx_notification_user` | One user's list, newest first |
| `idx_notification_unread` | The unread number. Partial: it contains only unread rows, so it stays small |
| `unique_notification` | No duplicates of one-time events |
| `idx_email_due` | The next emails to send. Partial: only `PENDING` rows |

With 200,000 rows on the test server, each of these queries used its index and took less than 1 ms.

### Running it

From `backend/`, with the backend stopped:

```bash
# 1. Backup
pg_dump -h localhost -U placement_user campus_placement > ~/campus_placement_backup_before_006.sql

# 2. Migrate (005 must have been run before)
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/006_notifications.sql

# 3. Check. It should list both tables with their indexes.
psql -h localhost -U placement_user -d campus_placement -c "\d notifications" -c "\d notification_emails"
```

The list starts empty. Older events create no notifications. The commands to undo it are at the end of the script.

If the new backend starts before the migration, it stops with a `missing table` message.

## 3. API

The same for every signed-in role. The user always comes from the token.

| Method and path | Result |
| --- | --- |
| `GET /api/notifications?unread=true&page=0&size=20` | One page, newest first. All parameters are optional, `size` is at most 100 |
| `GET /api/notifications/unread-count` | `{ "unread": 3 }` |
| `PATCH /api/notifications/{id}/read` | Marks one as read. 404 if it does not exist or belongs to someone else |
| `PATCH /api/notifications/read-all?upTo=120` | Marks all up to this id as read |

Both `PATCH` requests return the new unread number and can be repeated safely. `upTo` is the newest notification on the
screen, so one that arrives a moment before the click is not marked as read without being seen.

```json
{
  "id": 120,
  "type": "INTERVIEW_SCHEDULED",
  "title": "Interview scheduled: Technical",
  "message": "Your Technical interview for SDE at Company A is on 15 Jan 2027, 10:30 AM IST. Venue: Room 1.",
  "link": "/student/interviews",
  "createdAt": "2026-12-25T10:15:30.123456",
  "read": false
}
```

## 4. How it works

```mermaid
sequenceDiagram
    participant S as InterviewService
    participant N as PlacementNotifier and NotificationService
    participant D as PostgreSQL
    participant W as NotificationEmailWorker
    participant M as Mail server
    Note over S,D: transaction starts
    S->>D: lock, check, save the interview
    S->>N: interviewScheduled(interview)
    N->>D: INSERT notification and pending email
    Note over S,D: commit saves everything, rollback removes everything
    loop every 10 seconds
        W->>D: claim due emails (only committed rows are visible)
        W->>M: send, without a transaction
        W->>D: mark as SENT, or plan the next attempt
    end
```

| Class | Job |
| --- | --- |
| `NotificationType` | Every kind: its page, whether it is emailed, whether it can repeat |
| `PlacementNotifier` | Who is told, and the words |
| `NotificationService` | Saves, lists, counts and marks as read |
| `NotificationEmailSender` | Sends due emails and handles failures |
| `NotificationEmailWorker` | Runs the sender every 10 seconds |
| `Mailer` | Builds and sends one email. Password resets use it too |

### New jobs

`EligibilityService`, the same code that decides when a student applies, checks every verified student who is not selected
yet. The students are loaded with one query and all notifications are saved with one statement, so a thousand students
need as many database calls as one.

### How duplicates are prevented

| Situation | Protection |
| --- | --- |
| A double click or a repeated request | The row lock lets one request win. The other gets 409 and creates nothing |
| Saving an interview without a change | Nothing differs, so nobody is told |
| A bug that sends the same event twice | The unique index on user, type and record. `ON CONFLICT DO NOTHING` skips the second one |
| Two copies of the backend sending emails | `FOR UPDATE SKIP LOCKED`: each takes different rows |

An interview can be rescheduled several times, so such events are marked as repeatable and left out of the unique index.

### Profiles to review

| What the student does | The TPO is told |
| --- | --- |
| Creates the profile | "New profile to verify" |
| Edits it while it is still waiting for review | Nothing, because it is already in the queue |
| Corrects a returned profile | "Profile to verify again" |
| Adds a missing academic detail to a verified profile | "Profile to verify again", because the status goes back to pending |
| Changes the phone number or skills of a verified profile | Nothing, because no review is needed |

The text has the name and roll number, but no marks.

### A new drive venue

The TPO edits the title, registration deadline, mode and venue in one form. `PlacementDriveService.updateDrive` compares the
venue before and after, while the drive row is locked:

- **The venue differs:** one notification for the company and one for each applicant, whatever else changed in the same
  edit. It names the old and new venue, the unchanged time and the current registration deadline.
- **The venue is the same:** nothing is sent, even if other details changed or the form was saved twice.
- **The mode decides it:** changing to online removes the venue, and changing back adds one. Both count as a venue change.

The time can only change through "Reschedule", which cannot change the venue. So one operation never sends both messages.

### Emails: why a table and not an event listener?

Spring can publish an event and run a listener after the commit, in another thread. That was evaluated and not used
for emails:

| | `@TransactionalEventListener(AFTER_COMMIT)` with `@Async` | Pending emails in a table (used) |
| --- | --- | --- |
| Sent only after the commit | Yes | Yes, because uncommitted rows are invisible to the sender |
| The request waits for the mail server | No | No |
| The application stops right after the commit | The email is lost | It is sent after the restart |
| Retries after a restart | Lost, they are only in memory | Kept, they are in the table |
| What failed? | Only in the log | One SQL query |
| Delay | None | Up to 10 seconds |
| Cost | Little code | A table and one small query every 10 seconds |

This pattern is called a **transactional outbox**. `@Async` is still used for password resets: the user is waiting for that
email, can simply ask again, and a raw reset token must never be saved.

The in-app notification needs no event at all. It has to be in the same transaction, so a normal method call is the simplest
correct way.

### When sending fails

| Attempt | 1 | 2 | 3 | 4 | 5 |
| --- | --- | --- | --- | --- | --- |
| Wait before it | up to 10 s | 1 min | 5 min | 30 min | 2 h |

After the fifth failure, or when the news is older than 48 hours, the email becomes `FAILED`. The business operation and the
in-app notification are never affected.

**Does the retry state survive a restart?** Yes, it is in PostgreSQL. If the application stops while an email is being sent,
nobody knows whether it went out. It is tried again after 15 minutes. So every email is sent **at least once**, until it is given
up, and very rarely twice. Exactly once is not possible with SMTP.

```sql
-- Emails that were given up
SELECT n.id, n.type, e.attempts, e.last_error, n.created_at
FROM notification_emails e JOIN notifications n ON n.id = e.notification_id
WHERE e.status = 'FAILED' ORDER BY n.id DESC;
```

### Settings

They use the same `MAIL_` settings as password resets. These two are optional:

| Variable | Meaning | Default |
| --- | --- | --- |
| `NOTIFICATION_EMAILS_ENABLED` | `false` stops the sender. Emails keep being saved | `true` |
| `NOTIFICATION_EMAIL_POLL_MS` | Time between two checks | `10000` |

If it is switched on again later, emails older than 48 hours are not sent.

### In the browser

`NotificationProvider` wraps all signed-in pages. It asks for the unread number every 30 seconds, only while the tab is
visible, and at once when the user returns to the tab. If the number went up, an open list loads again. It also remembers
what was marked as read, so the bell and the history page always agree.

**Why polling and not WebSockets?** A delay of 30 seconds is fine here. Polling is a normal request with the normal token, needs
no open connection for each user, and repairs itself after a lost connection.

## 5. Adding notifications in a new module

1. Add a value to `NotificationType` with its page, `EMAIL` or `IN_APP_ONLY`, and `ONCE` or `REPEATABLE`.
2. Add a method to `PlacementNotifier` that chooses the recipients and the text.
3. Call it in the service, inside `@Transactional`, after the change and its audit record.
4. Test the recipient, the text, and that a refused action creates nothing.

The database and the frontend need no change. Never rename a value, because old rows contain its name.

## 6. Concepts used

| Concept | Where | In simple words |
| --- | --- | --- |
| Transactional outbox | `notification_emails` | "Save the intention to send together with the change, send later" |
| `Propagation.MANDATORY` | `NotificationService.send` | Must join the transaction of the event |
| `@Scheduled(fixedDelay)` | `NotificationEmailWorker` | Runs again some time after the last run has ended, so runs never overlap |
| `@ConditionalOnProperty` | `NotificationEmailWorker` | The class does not exist in tests, so tests never send emails by themselves |
| `FOR UPDATE SKIP LOCKED` | Claiming emails | "Give me rows that nobody else is working on" |
| Lease | `next_attempt_at` while sending | A claim that ends by itself, so a crash blocks nothing forever |
| Exponential backoff | Retry delays | Wait longer after each failure |
| `unnest` and `INSERT ... SELECT` | `NotificationService` | One statement for any number of recipients |
| `WITH ... RETURNING` | Same statement | The new ids go directly into the second table |
| Partial index | Unread, due, unique | An index over only the rows that matter |
| Idempotent request | Marking as read | Doing it twice has the same result as once |
| React context | `NotificationProvider` | One shared state for the bell and the page |

## 7. Security and concurrency

- Every query contains the user id from the token. Another user's notification gives 404, the same as one that does not exist.
- No endpoint creates, edits or deletes a notification.
- **Never in a text:** meeting links, resume links and interview feedback. Emails can be forwarded, so the link opens a page
  that needs a login.
- Names and reasons typed by users are escaped in the HTML email. Line breaks are removed from the subject, so nobody
  can add mail headers.
- Logs contain the number of the notification and the kind of error, never an address or a text.
- The sender holds no lock and no transaction while it talks to the mail server, so a slow mail server never blocks the
  database.
- Notifications are saved last, after all other locks. They add no new lock order and so no new deadlock.

## 8. Tests

| Where | What |
| --- | --- |
| `NotificationApiTest` | Recipients of every event, refusals, rollback, duplicates, simultaneous requests, profiles to review, venue changes, number of queries, ownership, reading, and emails: commit, retries, giving up, crash, expiry, several senders, escaping, logs |
| `e2e/notifications.test.mjs` | The bell and the page in a browser, links, errors, phone layout, and one email to a local test mailbox |

```bash
cd backend && ./scripts/test-isolated.sh
cd ../e2e && ./run.sh          # after the first one has finished
```

No test sends a real email.

## 9. Try it by hand

Use accounts whose addresses you own, because this sends real emails if the `MAIL_` settings are filled in. To try it
without emails, set `NOTIFICATION_EMAILS_ENABLED=false` in `.env`.

1. Run the migration, then start the backend and frontend.
2. As a **student**, look at the bell. It has no number, and the list is empty.
3. As the **TPO** in another browser, verify this student. Within 30 seconds the student's bell shows 1.
4. As a **company**, publish a job the student is eligible for, and one with a minimum CGPA that is too high. Only the first
   one is announced.
5. As the student, open the notification. The job opens and the number goes down. Apply.
6. The company's bell shows the application. Shortlist the student and schedule an interview.
7. The student gets a notification and, some seconds later, an email.
8. Save the same interview again without a change. Nothing new arrives. Change the time: both times are in the text.
9. As the company, request a slot. As the TPO, open the notification and reject it with a reason. The company sees the reason.
10. Open "View all notifications", try the filter and "Mark all as read".
11. As the student, add a missing academic detail, such as the 10th percentage. The TPO is told to verify the profile again.
12. As the TPO, edit a scheduled drive that has applicants. Change only the title: nobody is told. Change the venue and the
    deadline together: the company and each applicant get one notification.
13. **A mail failure:** stop the backend, set a wrong `MAIL_PASSWORD` and start it again. Reschedule the interview. It
    works, and the log shows the next attempt. Then restore the password and restart: the email still arrives.

## 10. Known limitations

- It starts with migration 006. Older events have no notification.
- The number can be 30 seconds late, and an email some seconds.
- An email can very rarely arrive twice. If an email was delayed by failures, it can arrive after a newer one. The application
  always shows the latest details.
- "Sent" means that the mail server accepted it. It can still end up in spam or bounce.
- A job is announced once, when it is published. Students who are verified or become eligible later see it in the job list. A
  student who is verified in the same second can miss the notice.
- Old notifications are never deleted. A yearly cleanup could be added when the table becomes large.
- Users cannot choose which emails they get.

## 11. Interview questions

1. **Why save the notification in the same transaction?**
   A rollback removes it too, so nobody hears about something that did not happen. And no committed event is forgotten.
2. **Why not send the email directly in the service?**
   The email cannot be taken back after a rollback, and a slow mail server would keep the transaction and its locks open.
3. **What is a transactional outbox?**
   The message is first saved in a table, in the same transaction as the change. A separate worker sends it later.
4. **Why not `@TransactionalEventListener` with `@Async`?**
   The event is only in memory. A restart between the commit and the sending loses it without a trace.
5. **At least once or exactly once?**
   At least once. After a crash between sending and marking, nobody can know if the mail server accepted it. A second
   interview email is less harmful than none.
6. **What does `SKIP LOCKED` do?**
   Another sender skips rows that are being claimed instead of waiting, so two backends share the work.
7. **Why not keep the lock while sending?**
   It would keep a database connection busy during slow network calls. A claim with an end time does the same job.
8. **How do you notify 1,000 students without 1,000 queries?**
   One query loads them with everything the eligibility check needs. One `INSERT ... SELECT unnest(...)` saves all rows.
9. **How are duplicates prevented?**
   Locks and status rules first, then a unique partial index as the last safeguard.
10. **Why is the unread index partial?**
    Most notifications are read sooner or later. The index contains only the unread ones, so counting stays fast.
11. **Why 404 and not 403 for another user's notification?**
    403 would confirm that it exists.
12. **Would you use Kafka for this?**
    Not at this size. PostgreSQL is already there and gives atomic saving. A message broker makes sense with many services or very
    high volume, and even then an outbox is needed to connect it safely.
