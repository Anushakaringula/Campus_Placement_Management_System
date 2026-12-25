# Campus Placement Management System: backend

Java 21, Spring Boot 4, Spring Security (JWT), Spring Data JPA and PostgreSQL.

## Run locally

1. Copy `.env.example` to `.env` and fill in your own values. `.env` is ignored by Git.
2. For a new, empty database only, create the tables: `psql -U placement_user -d campus_placement -f db/schema.sql`
3. Start the API on port 8080: `bash ./mvnw spring-boot:run`

Hibernate only validates the tables (`ddl-auto=validate`). It never creates or changes them.

## Database migrations

An existing database needs each new script in `db/migrations/`, run once by hand before starting the new backend.
Skip them for a new database, because `db/schema.sql` already includes them.

```bash
# From backend/. Take a backup first.
pg_dump -h localhost -U placement_user campus_placement > ~/campus_placement_backup.sql
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/001_student_verification.sql
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/002_password_reset_tokens.sql
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/003_drive_slots_and_bookings.sql
```

| Script | Change |
| --- | --- |
| `001_student_verification.sql` | Adds the review status, reviewer, time and reason to `students`. Existing profiles become PENDING. |
| `002_password_reset_tokens.sql` | Adds the empty table `password_reset_tokens`. |
| `003_drive_slots_and_bookings.sql` | Adds the empty tables `drive_slots` and `drive_booking_requests`, and five empty columns to `placement_drives`. Existing drives keep their data and get no time. |

## Create the first TPO account (local development)

No API can create a TPO, and no privileged account is built in. Someone with database access adds one:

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

## Password reset by email

`POST /api/auth/forgot-password` takes `{ email }` and always gives the same answer. If the account exists, a link is
emailed. `POST /api/auth/reset-password` takes `{ token, password }`. A bad link returns 400 with an error on `token`.

- The token is 256 random bits. The database holds only its SHA-256 hash. It works once and expires after 15 minutes.
- A new request deletes the user's unused token, so only the newest link works.
- The account is looked up and the email sent in the background, so the response time does not show if an account exists.
- Limits per 15 minutes: 3 requests per email address and 20 per IP address. Over the limit returns 429. The counts are
  in memory: they reset on a restart and are not shared between several copies of the backend.
- If sending fails, the user sees the usual answer and the reason is logged without the address or the link.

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
| `FRONTEND_BASE_URL` | Start of the link in the email | `http://localhost:5173` |

For Gmail, turn on 2-Step Verification, create an app password at <https://myaccount.google.com/apppasswords> and use
its 16 characters without spaces. Your normal password does not work. School or work accounts may not offer app passwords.

**When deployed:** set `FRONTEND_BASE_URL` to the public HTTPS address, and make the web server send `index.html` for
`/reset-password`. Behind a reverse proxy every request seems to come from the proxy, so all users would share one IP
limit. Set `SERVER_FORWARD_HEADERS_STRATEGY=native`, but only if clients cannot reach the backend directly, because they
could then invent their address. Web server access logs may record the link's token, so do not log query strings for that page.

## Student verification

The TPO reviews each student's academic details. Only VERIFIED students can apply.

| From | To | How |
| --- | --- | --- |
| (new profile) | PENDING | Student creates a profile |
| PENDING | VERIFIED | TPO verifies |
| PENDING, VERIFIED | REJECTED | TPO returns the profile with a reason |
| REJECTED | PENDING | Student saves the profile again |

- **This is an administrative review.** VERIFIED means that a TPO checked the submitted details by hand. The system
  is not connected to official academic records and does not check against them.
- Roll number, branch, graduation year and CGPA are locked while VERIFIED. The phone number can still change.
- The verify request carries the details the TPO saw. If the student changed them in the meantime it returns 409.
- Returning a profile does not withdraw applications the student already made.
- Only the latest review is stored. There is no review history.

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

**One student, one placement.** Once a company selects a student, the student is placed and every new application is
refused with 422, inside or outside a drive. Nothing is saved for it. `EligibilityService` applies the rule.
Applications sent before the selection are not changed, so another company can still select the student.

**Locking.** Applying takes a shared lock (`FOR SHARE`) on the job row, so students do not block each other but
closing the job has to wait, and the other way round. Every status change locks the application row. Code that
needs both must lock the job first. Applying also takes a shared lock on the student row, so a profile cannot be
returned halfway through, and on the drive row, so a drive cannot end halfway through.

The lock order for the whole system is **student, job, drive, schedule, slot, booking request, application,
interview, user**. No transaction may lock them in another order, so two transactions can never wait for each other in a circle.

| Action | Locks, in order |
| --- | --- |
| Apply | student (shared), job (shared), drive (shared), then inserts the application |
| Create, edit or publish a job | job (exclusive, if it exists), drive (shared) |
| Close a job | job (exclusive) |
| Edit, start or complete a drive | drive (exclusive) |
| Create or edit a slot | schedule, then the slot (exclusive, if it exists) |
| Block or unblock a slot | slot (exclusive) |
| Request a slot, or create a drive directly | slot (exclusive), then inserts the request or drive |
| Approve, reject or cancel a request | slot (exclusive), booking request (exclusive). Approval then inserts the drive |
| Cancel a drive | drive (exclusive), slot (exclusive), booking request (exclusive) |
| Reschedule a drive | drive (exclusive), both slots by id (exclusive), booking request (exclusive) |
| Edit, verify or return a profile | student (exclusive) |
| Change an application's status | application (exclusive), then its scheduled interviews if the new status is final. Selecting first locks the student (exclusive) |
| Schedule an interview | application (exclusive), then inserts the interview |
| Reschedule, complete or cancel an interview | application (exclusive), interview (exclusive) |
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
- An applicant cannot have the same round scheduled twice. Case and extra spaces are ignored. A round can be scheduled
  again after it was cancelled or completed.
- When an application becomes SELECTED, REJECTED or WITHDRAWN, its scheduled interviews are cancelled in the same
  transaction. Completed ones are not touched.
- "Upcoming" means scheduled for today or later, so an interview stays upcoming while the student is joining it.
- Feedback is internal to the company. Only `CompanyInterviewResponse` has the field; the student and TPO responses do not.

**Locking.** Every interview change and every application status change locks the same application row first, so they
run one after the other. This is also what prevents duplicate rounds. The limitation is that the database itself has no
unique constraint for rounds, so a row inserted directly in SQL is not checked.

## Statistics and resumes

**Placement percentage** is distinct students with at least one SELECTED application, divided by all student
profiles, times 100. It is 0 when there are no profiles. It is not limited to one placement season.

**Resumes** are optional links. Uploading and storing files is outside this MVP, and the server never opens a link.

## Tests

```bash
./scripts/test-isolated.sh
```

This starts a temporary PostgreSQL server, loads `db/schema.sql`, runs every test and deletes the server.
It never connects to your real database. Plain `./mvnw test` uses the database in `.env`, but skips the tests that
write data.

After changing the schema by hand, export it again so the tests match:
`pg_dump --schema-only --no-owner --no-privileges campus_placement > db/schema.sql`

Browser tests for the whole system are in `../e2e`.
