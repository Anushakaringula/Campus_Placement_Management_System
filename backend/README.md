# Campus Placement Management System: backend

Java 21, Spring Boot 4, Spring Security (JWT), Spring Data JPA and PostgreSQL.

## Run locally

1. Copy `.env.example` to `.env` and fill in your own values. `.env` is ignored by Git.
2. Create or update the tables: `bash scripts/db.sh local check`, then `bash scripts/db.sh local migrate`
3. Start the API on port 8080: `bash ./mvnw spring-boot:run`

To put it online: [../docs/DEPLOYMENT.md](../docs/DEPLOYMENT.md)

## Database migrations

Flyway runs the files in `src/main/resources/db/migration/`, each exactly once and in order. Hibernate only validates the tables
(`ddl-auto=validate`). It never creates or changes them.

| File | Change |
| --- | --- |
| `V1__baseline.sql` | Everything up to the script 012 below, with the 9 branches and the default placement policy |
| `V2__pending_registrations.sql` | Adds the empty table `pending_registrations`. No existing table changes |
| `V3__check_constraints.sql` | The database refuses values that the Java enums and rules do not know. Changes no row, and stops if one is invalid |
| `V4__job_indexes.sql` | Indexes for the jobs of a company and of a drive |
| `V5__rejection_details.sql` | Reason, person and time of a rejection. Older ones are filled from the audit log where it knows them |
| `V6__job_vacancies.sql` | Number of vacancies of a job. Empty for existing jobs |
| `V7__interview_overlap.sql` | Duration of interviews, and no overlapping interviews of one student. Stops with their ids if there are some |

| Command | What it does |
| --- | --- |
| `scripts/db.sh local check` | Compares your database with the migrations. Changes nothing |
| `scripts/db.sh local baseline` | Once, for a database that was made by hand from 001 to 012. Marks V1 as done |
| `scripts/db.sh local migrate` | Runs what is missing. An empty database gets everything |
| `scripts/db.sh neon check`, `migrate` | The same for Neon, with `.env.neon` |

- On your computer nothing runs when the backend starts (`FLYWAY_ENABLED=false`). If a table is missing, Hibernate stops the start and names it.
- Online, the backend migrates before it answers requests.
- A database that is not empty and that Flyway does not know is always refused, never assumed to be right.
- **A new change** is a new file `V8__….sql`. Never edit one that has run.
- `db/migrations/001` to `012` are the scripts that were run by hand before Flyway. They are kept as history and are part of V1.

## Create the first TPO account (local development)

No API can create a TPO, and no privileged account is built in. There are two ways.

**With environment variables:** start the backend once with `FIRST_TPO_NAME`, `FIRST_TPO_EMAIL` and `FIRST_TPO_PASSWORD` (12 characters or
more), and remove them afterwards. This works only while there is no TPO at all, so it can never add a second one.

**In the database:**

1. Run `scripts/hash-password.sh`, enter the new password and copy the printed hash.
2. Open `psql -h localhost -U placement_user -d campus_placement` and enter these lines one at a time:

```sql
\prompt 'Name: ' name
\prompt 'Email: ' email
\prompt 'Hash: ' hash
BEGIN;
INSERT INTO users (name, email, password, role)
VALUES (trim(:'name'), lower(trim(:'email')), trim(:'hash'), 'TPO')
RETURNING id, name, email, role, length(password) AS hash_length;
-- Expect one row with role TPO and hash_length 60. Otherwise run ROLLBACK;
COMMIT;
```

3. Log in at `/login`.

Do not use this method for companies: a company also needs a row in `companies`. The TPO creates both
together from the Companies page.

## Company passwords

The TPO sets an initial password and shares it privately, outside the application. This is an MVP
shortcut, because the TPO knows the password. A production system should send an expiring invitation link and make the
representative choose a password.

## Registration

A student enters a name and an email address, and then chooses a password through a link that was sent there. Only that creates the account.

- `POST /api/auth/register` takes `{ name, email }` and always gives the same answer. `POST /api/auth/register/confirm` takes `{ token, password }`.
- Until the link is used there is only a row in `pending_registrations`, so nobody can block the address of a classmate.
- An address that already has an account gets an email that says so. The answer on the website does not show it.
- The link works once and for 24 hours. The database holds only the hash of its token.
- Limits per 15 minutes: 3 requests per address and 20 per network address (`REGISTRATION_MAX_PER_IP`).

## Password reset by email

`POST /api/auth/forgot-password` takes `{ email }` and always gives the same answer. If the account exists, a link is
emailed. `POST /api/auth/reset-password` takes `{ token, password }`. A bad link returns 400 with an error on `token`.

- The token is 256 random bits. The database holds only its SHA-256 hash. It works once and expires after 15 minutes.
- A new request deletes the user's unused token, so only the newest link works.
- The account is looked up and the email sent in the background, so the response time does not show if an account exists.
- Limits per 15 minutes: 3 requests per email address and 20 per IP address. Over the limit returns 429. The counts are
  in memory: they reset on a restart and are not shared between several copies of the backend.
- If sending fails, the user sees the usual answer and the reason is logged without the address or the link.
- Emails with a token have no button (`Mailer.sendSecretLink`), because Brevo would replace its address and then see the token.

**Sessions.** Each JWT carries `password_version`, a keyed fingerprint of the password hash it was issued for. Every
request compares it with the current hash, so changing a password ends all of that user's sessions at once. This costs
one primary key lookup per request.

### Email settings

Set these in `.env`. Without them the application still starts, but no email is sent.

| Variable | Meaning | Default |
| --- | --- | --- |
| `MAIL_HOST`, `MAIL_PORT` | SMTP server. It must support STARTTLS. | `smtp.gmail.com`, `587` |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | SMTP login | empty |
| `MAIL_FROM` | Sender address | `MAIL_USERNAME` |
| `MAIL_PROVIDER` | `smtp`, or `brevo` for Brevo's HTTP API with `BREVO_API_KEY` | `smtp` |
| `FRONTEND_BASE_URL` | Start of the link in the email | `http://localhost:5173` |
| `NOTIFICATION_EMAILS_ENABLED` | `false` stops notification emails, but not password resets | `true` |
| `NOTIFICATION_EMAIL_POLL_MS` | Time between two checks for unsent notification emails | `10000` |

For Gmail, turn on 2-Step Verification, create an app password at <https://myaccount.google.com/apppasswords> and use
its 16 characters without spaces. Your normal password does not work. School or work accounts may not offer app passwords.

**Visitor addresses.** The limits count network addresses. Online, every request comes from the hosting platform, so `CLIENT_IP_HEADER` names the
header with the real address (`CF-Connecting-IP` on Render). Set it only if visitors cannot reach the backend directly, because they could then invent it.

## Health and request ids

- `GET /api/health` says only that the application runs. Render uses it. It never asks the database, so a short outage does not restart a healthy application.
- `GET /api/health/ready` also asks the database: 200 `UP` or 503 `DOWN`. It waits at most 3 seconds and keeps the answer for 30 seconds.
  Look at it by hand. A monitor that calls it all the time keeps Neon awake and uses up the free hours.
- Every request has an id: in the header `X-Request-Id`, in every log line it causes (also those of the emails sent in the background), and in the
  body of an unexpected error, where the website shows it as "Reference". Search the log for it. `[-]` marks a scheduled task or the start.
- An id sent by the caller is used only if it has 8 to 64 letters, digits or hyphens.

## Student verification

The TPO reviews each student's academic details. Only VERIFIED students can apply.

| From | To | How |
| --- | --- | --- |
| (new profile) | PENDING | Student creates a profile |
| PENDING | VERIFIED | TPO verifies |
| PENDING, VERIFIED | REJECTED | TPO returns the profile with a reason |
| REJECTED | PENDING | Student saves the profile again |
| VERIFIED | PENDING | Student adds a detail that was missing |

- **This is an administrative review.** VERIFIED means that a TPO checked the submitted details by hand. The system
  is not connected to official academic records and does not check against them.
- Every saved academic detail is locked while VERIFIED. The phone number can still change, and so can the skills.
- A VERIFIED student can add details that are still missing. The profile then becomes PENDING, and the student cannot
  apply until the TPO has verified it again.
- The verify request carries the details the TPO saw. If the student changed them in the meantime it returns 409.
- Returning a profile does not withdraw applications the student already made.
- `students` holds only the latest review. Earlier ones are in the audit log.

## Eligibility

`EligibilityService.check()` is the only place that decides who may apply. It runs when jobs are shown and again when a
student applies. Every rule of a job is optional.

| Rule of the job | Compared with | Notes |
| --- | --- | --- |
| Branches, graduation years | Branch code, graduation year | Any one of the chosen values is enough |
| Minimum CGPA, 10th percentage | The same value | The limit itself passes |
| Minimum 12th / PUC / Diploma percentage | The one qualification the student completed | One limit for all three |
| Maximum active backlogs, total backlogs | The same value | Total includes cleared backlogs, so active is never more than total |
| Required skills | The student's own list | All are needed. Capital letters and extra spaces do not matter |

- **A missing detail fails only a rule that needs it.** Older profiles therefore keep working for older jobs.
- The response has `reasons` (one sentence per failed rule) and `criteria` (rule, required, actual, passed).
- **Skills are self-declared.** Nobody verifies them, they never change the verification status, and every screen says so.
- **Branches** come from the table `branches`. A profile whose older text matched no standard branch keeps that text, and
  `branchName` is null. It cannot pass a branch rule until the student chooses a standard branch.
- To add a branch: `INSERT INTO branches (code, name) VALUES ('BIOTECH', 'Biotechnology');`

More: [../docs/features/01-advanced-eligibility.md](../docs/features/01-advanced-eligibility.md)

## Drive slots and booking requests

A drive can take place only in a slot of the institute's calendar. The TPO creates the slots. A company asks for an
available one, and the TPO approves or rejects the request. Approval creates the drive.

| Slot | Meaning | Next |
| --- | --- | --- |
| AVAILABLE | Companies can request it, until it starts | RESERVED, BOOKED, BLOCKED |
| RESERVED | One pending request holds it | BOOKED, AVAILABLE |
| BOOKED | A drive holds it | AVAILABLE |
| BLOCKED | Closed by the TPO, for example for exams | AVAILABLE |

| Request | Next | Who |
| --- | --- | --- |
| PENDING | APPROVED, REJECTED | TPO |
| PENDING | CANCELLED | Company that sent it |
| APPROVED | CANCELLED | Only by the TPO cancelling the drive |

- Slots cover the whole institute and never overlap, whatever their status. The end is not included, so 09:00-13:00
  and 13:00-17:00 can both exist. A slot starts in the future and ends on the same day.
- Times are local time in India without an offset, such as `2027-01-15T09:00`. A value with an offset or `Z` is refused.
- `SlotService` is the only place that gives a drive its time. Approving a request, creating a drive directly and
  rescheduling all go through it, so none of them can skip the calendar. Editing a drive cannot change its time.
- Companies see only the times that are free, never who holds the others. Students see only confirmed drives.
- The TPO chooses the venue when approving and may change the registration deadline.
- A request keeps the times that were asked for, even if the slot is edited or the drive is moved later.

| Event | Slot | Request | Jobs, applications, interviews |
| --- | --- | --- | --- |
| Cancel a confirmed drive | AVAILABLE again | CANCELLED, still showing when it was approved | Not changed |
| Complete a drive | Stays BOOKED | Stays APPROVED | Not changed |
| Reschedule (SCHEDULED only) | Old one AVAILABLE, new one BOOKED | Stays APPROVED | Not changed. Interviews keep their own times |

A slot that has started cannot be booked, even if it becomes AVAILABLE again.

**Overlaps.** The service checks first, so the TPO gets a clear message. The exclusion constraint `no_overlapping_slots`
is the final guard, and `no_overlapping_drives` does the same for active drives. Both return 409.

**Drives from before migration 003** have a date but no time, and none is made up. Until such a drive ends or gets a
slot, nobody can book its date and it cannot be edited or started. To give it a time, create a slot in the calendar, open the drive and choose
"Assign slot" (`PATCH /api/tpo/drives/{id}/reschedule`). The slot may be on another date.
The constraint `chk_active_drive_has_slot` enforces this. It is `NOT VALID`, which means that PostgreSQL accepted the
old rows but checks every new or changed one.

## Placement drives

The TPO manages drives. They come from approved booking requests, or the TPO creates one directly in an available slot. A company adds its own draft jobs to its own drives. A job without a drive is a
standalone job and works as before.

| From | To |
| --- | --- |
| SCHEDULED | ONGOING, CANCELLED |
| ONGOING | COMPLETED, CANCELLED |

COMPLETED and CANCELLED are final. Any other move returns 409. `DriveStatus` defines these rules.

- Only SCHEDULED drives can be edited or rescheduled, and the company never changes.
- The registration deadline cannot be after the drive date. A new deadline must be today or later, using the date in India.
- OFFLINE and HYBRID drives need a venue. ONLINE drives cannot have one.
- A student can apply while the drive is SCHEDULED or ONGOING, until the end of the earlier of the drive and job
  deadlines. `EligibilityService` checks both.
- Ending a drive never changes its jobs or applications. The company can still process existing applicants.
- A draft cannot join or be published in a drive that has ended. The company can move it out and publish it.

## Applications

Statuses move only in these directions. `ApplicationStatus` defines them and nothing else can change a status.

| From | To | Who |
| --- | --- | --- |
| APPLIED | SHORTLISTED, REJECTED | Company that owns the job |
| SHORTLISTED | SELECTED, REJECTED | Company that owns the job |
| APPLIED, SHORTLISTED | WITHDRAWN | Student who applied |

SELECTED, REJECTED and WITHDRAWN are final. Any other move returns 409.

Rejecting needs a reason (`{"reason": "…"}`, up to 500 characters). The reason, the person and the time are saved with the application, also
when a failed round caused it. Only the company and the TPO can read them. No response, notification or email to the student contains them.

**Placed students.** By default, a student is placed once a company selects them, and every new application is refused with 422,
inside or outside a drive. Nothing is saved for it. The TPO can change this rule, see "Placement policies".
`EligibilityService` applies it. Applications sent before are not changed, so another company can still select the student.

**Locking.** Applying takes a shared lock (`FOR SHARE`) on the job row, so students do not block each other but
closing the job has to wait, and the other way round. Every status change locks the application row. Code that
needs both must lock the job first. Applying also takes a shared lock on the student row, so a profile cannot be
returned halfway through, and on the drive row, so a drive cannot end halfway through.

The lock order for the whole system is **policy, student, job, drive, schedule, slot, booking request, application,
interview, offer, user**. No transaction may lock them in another order, so two transactions can never wait for each other in a circle.

| Action | Locks, in order |
| --- | --- |
| Change the placement policy | policy (exclusive) |
| Apply | policy (shared), student (shared), job (shared), drive (shared), then inserts the application |
| Create, edit or publish a job | job (exclusive, if it exists), drive (shared) |
| Close a job | job (exclusive) |
| Change the vacancies of a job | job (exclusive), its overdue offers by id (exclusive) |
| Edit, start or complete a drive | drive (exclusive) |
| Create or edit a slot | schedule, then the slot (exclusive, if it exists) |
| Block or unblock a slot | slot (exclusive) |
| Request a slot, or create a drive directly | slot (exclusive), then inserts the request or drive |
| Approve, reject or cancel a request | slot (exclusive), booking request (exclusive). Approval then inserts the drive |
| Cancel a drive | drive (exclusive), slot (exclusive), booking request (exclusive) |
| Reschedule a drive | drive (exclusive), both slots by id (exclusive), booking request (exclusive) |
| Edit, verify or return a profile, or change skills | student (exclusive) |
| Change an application's status | application (exclusive), then its scheduled interviews if the new status is final. Selecting first locks the students by id (exclusive). Shortlisting and selecting lock the job (shared) before the application |
| Plan recruitment rounds or save results | job (exclusive) |
| Open, publish or cancel a round, or correct a result | job (exclusive), its applications by id (exclusive), then interviews |
| Schedule an interview | student (exclusive), job (shared), application (exclusive), then inserts the interview |
| Reschedule an interview | student (exclusive), job (shared), application (exclusive), interview (exclusive) |
| Complete or cancel an interview | job (shared), application (exclusive), interview (exclusive) |
| Release an offer | job (exclusive), application (exclusive), overdue offers of the job by id (exclusive), the active offer of the application (exclusive), then inserts the offer |
| Accept an offer | policy (shared), student (exclusive), offer (exclusive) |
| Decline or revoke an offer | offer (exclusive) |
| Expire overdue offers | the offers (exclusive), leaving out those in use |
| Request or use a password reset | user (exclusive), then the token |

"Schedule" is a PostgreSQL advisory lock: a number that stands for the whole calendar. A new slot has no row to lock yet,
so without it two requests could both check for overlaps before either one is saved.

The database constraint `unique_student_job` is the final guard against duplicate applications.

## Interviews

A company schedules interview rounds for its own SHORTLISTED applicants. Interviews are optional: an applicant can be
selected without one. Statuses move from SCHEDULED to COMPLETED or CANCELLED, and both are final. There is no pass or
fail, because the result is the application's status.

- `scheduled_at` holds local time in India. Clients send and receive it without an offset, such as `2027-01-15T10:30`.
- A new time must be in the future. An interview can be completed only once its scheduled time has been reached.
- ONLINE needs a meeting link and has no venue. OFFLINE needs a venue and has no meeting link.
- An interview takes 15 to 480 minutes, 60 if nothing is sent.
- A student cannot have two scheduled interviews at the same time, also not at two companies. One may start when the other
  ends. The student is locked while a time is chosen, and the exclusion constraint `no_overlapping_interviews` is the final
  guard. The company only reads that the time is taken, not by whom.
- An applicant cannot have the same round scheduled twice. Case and extra spaces are ignored. A round can be scheduled
  again after it was cancelled or completed.
- When an application becomes SELECTED, REJECTED or WITHDRAWN, its scheduled interviews are cancelled in the same
  transaction. Completed ones are not touched.
- "Upcoming" means scheduled for today or later, so an interview stays upcoming while the student is joining it.
- Feedback is internal to the company. Only `CompanyInterviewResponse` has the field; the student and TPO responses do not.

**Locking.** Every interview change and every application status change locks the same application row first, so they
run one after the other. This is also what prevents duplicate rounds. The limitation is that the database itself has no
unique constraint for rounds, so a row inserted directly in SQL is not checked.

## Recruitment rounds

A company can plan rounds for a job (tests, discussions, interviews). Tests take place outside the portal.

- Rounds go from PLANNED to OPEN to PUBLISHED. An optional round can be SKIPPED. One round of a job is open at a time.
- Results are saved first and published later. Until then only the company sees them.
- Not passing a mandatory round rejects the application when the results are published.
- With rounds, selection needs a published pass in every mandatory one. Without rounds nothing changes.
- Interviews of an interview round are normal interviews, linked to the round by the backend.
- After the first round is opened, the process is fixed. Only schedules and instructions can change.
- An open round can be cancelled with a reason. A mandatory one always gets a replacement, so it cannot be bypassed.
- A published result can be corrected with a reason, unless a later round or the selection depends on it.
- Bulk saving, shortlisting and selecting are all or nothing.

`RoundGate` is the only place where the application and interview modules ask about rounds. Every change of a process locks the
job row, and a version number stops an old page from overwriting a newer result.

More: [../docs/features/05-recruitment-rounds.md](../docs/features/05-recruitment-rounds.md)

## Offers

A company releases an offer to a SELECTED applicant. The student accepts or declines it before the deadline.

- RELEASED goes to ACCEPTED, DECLINED, EXPIRED or REVOKED. All four are final.
- The terms never change after the release. To correct one, the company revokes the offer and releases a new one.
- An application has at most one released or accepted offer. The partial unique index `unique_active_offer` guarantees it.
- A job has a number of vacancies. Offers that are RELEASED or ACCEPTED use a place. A declined, revoked or expired offer gives it back.
  The job is locked while an offer is released, so two releases at the same moment cannot both take the last place.
- Publishing needs the number. Jobs published before it existed have none, and get no new offers until the company sets it with
  `PATCH /api/company/jobs/{id}/vacancies`. It can be changed at any time, but not below the places in use.
- An offer is expired from its deadline on, because every read and answer compares it with the clock. A background task saves
  the state and tells both sides. It runs every 60 seconds (`OFFER_EXPIRY_POLL_MS`).
- The application stays SELECTED. The statistics count selected students and students with an accepted offer separately.

More: [../docs/features/06-offer-management.md](../docs/features/06-offer-management.md)

## Placement policies

The TPO sets when a student counts as placed, what placed students can still apply for, how many offers a student can accept, whether a
profile must be verified, and which batches take part. There is one policy, in one row. Its default values are the old fixed rules.

- `PolicyGate` gives other modules the policy and the student's standing. `EligibilityService` stays the only place that decides about applying.
- Applying and accepting check the policy again and hold a shared lock on it. A change takes an exclusive lock and needs the current version.
- A change applies to new applications and new acceptances. Nothing that was decided before is touched.

More: [../docs/features/07-placement-policies.md](../docs/features/07-placement-policies.md)

## Audit log

Every successful review, account, job, slot, booking, drive, application, interview, round, resume, offer and policy change adds one row to
`audit_logs`: who, their role, what, on which record, the changed fields before and after, and when.

- Services call `AuditService` inside their own transaction, so a change and its record are saved together or not at
  all. A refused action leaves no record.
- `AuditState` lists the recorded fields one by one. It refuses whole objects and any field named like a password,
  token, secret or JWT. Meeting links, resume links and interview feedback are recorded only as "Hidden".
- A trigger refuses `UPDATE`, `DELETE` and `TRUNCATE`. The table's owner could still remove the trigger in `psql`.
- Only the TPO can read it: `GET /api/tpo/audit-logs` and `GET /api/tpo/audit-logs/{id}`. Nothing can write to it.
- Logins, registrations, password resets and draft profile edits are not recorded.

**To record a new action:** add it to `AuditAction` (and `AuditResource` for a new kind of record), call
`recordCreated`, `recordChange` or `recordStatus` after the change (`recordSystemStatus` if nobody did it), and add its label to `frontend/src/utils/audit.js`.
The database needs no change.

More: [../docs/features/02-audit-logging.md](../docs/features/02-audit-logging.md)

## Notifications

Reviews, new jobs, applications, interviews, rounds, offers, policy, bookings and drive changes notify the people affected, never the person
who acted.

- `PlacementNotifier` decides who is told and in which words. It runs in the transaction of the event, so a rollback
  removes the notification too.
- The placement office is told when a profile needs a review: a new one, a corrected one, or a verified one with a new detail.
- A new drive venue is announced once for each edit, whatever else changed with it.
- New jobs are announced only to students who could apply right now, and never by email.
- Important types are also emailed. The email is first saved in `notification_emails`, and a background task sends it
  after the commit. The task checks every 10 seconds, retries four times over about 2.6 hours, and continues after a restart.
- A mail failure never affects the operation. An email can very rarely be sent twice.
- Meeting links, resume links and feedback are never in a text.
- Every role reads its own with `GET /api/notifications` and `GET /api/notifications/unread-count`, and marks them
  with `PATCH /api/notifications/{id}/read` and `PATCH /api/notifications/read-all`.

**To add a new kind:** add it to `NotificationType`, add a method to `PlacementNotifier` and call it after the change.
The database and the frontend need no change.

More: [../docs/features/03-notification-center.md](../docs/features/03-notification-center.md)

## Analytics, calendar and CSV imports

- **Analytics:** PostgreSQL calculates everything (`AnalyticsRepository`). Every rate is defined in
  [../docs/features/08-analytics-reports.md](../docs/features/08-analytics-reports.md).
- **Reports:** CSV files with the filters of the page. Text that a spreadsheet would run as a formula gets an apostrophe.
- **Calendar:** read only, from the records of the other modules. More: [../docs/features/09-unified-calendar.md](../docs/features/09-unified-calendar.md)
- **Imports:** preview, then confirm. Students are only created, never changed, and choose their first password with "Forgot password".
  Round results stay unpublished. More: [../docs/features/10-csv-import.md](../docs/features/10-csv-import.md)

`PASSWORD_RESET_MAX_PER_IP` (default 20 in 15 minutes) counts password resets from one network address. A campus often shares one
address, so raise it before many imported students choose a password at once.

## Statistics and resumes

**Placement percentage on the dashboard** is distinct students with at least one SELECTED application, divided by all student
profiles, times 100. If the placement policy counts students only after they accept an offer, distinct students with an accepted offer. There is none without profiles. It is not limited to one placement season.

A resume is optional. It is an uploaded version or, as before, a link. The server never opens a link.

## Resumes and files

- PDF only, up to 5 MB (`spring.servlet.multipart.max-file-size`). `PdfCheck` looks at the content. It is not a virus scanner.
- Every upload is a new version. An application keeps the exact version, which then cannot be deleted.
- Files are private: only the student, the company of the application and the TPO can read them, always through the API.
- `FileStorage` is the only place that knows where files are. `LocalFileStorage` keeps them in `backend/storage/`,
  which Git ignores, and `SupabaseFileStorage` in a private bucket.
- `StoredFiles` keeps files and database in step after failures. A background task deletes files that are not needed.

| Variable | Meaning | Default |
| --- | --- | --- |
| `STORAGE_DIRECTORY` | Folder for uploaded files | `storage`, inside `backend/` |
| `STORAGE_TYPE` | `local`, or `supabase` with `SUPABASE_URL`, `SUPABASE_SECRET_KEY` and `SUPABASE_BUCKET` | `local` |

**A database backup does not contain the files.** See [../docs/BACKUP.md](../docs/BACKUP.md).

More: [../docs/features/04-resume-management.md](../docs/features/04-resume-management.md)

## Tests

```bash
./scripts/test-isolated.sh
```

This starts a temporary PostgreSQL server, lets Flyway create everything, runs every test and deletes the server.
It never connects to your real database. Plain `./mvnw test` uses the database in `.env`, but skips the tests that
write data.

`./scripts/test-migrations.sh` tests `db.sh`, a new and an old database, refusals, the backup and the restore.

Browser tests for the whole system are in `../e2e`.
