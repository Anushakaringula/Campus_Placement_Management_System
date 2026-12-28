# Feature 6: Offer management

Until now the process ended when a company selected a student. Selection is the company's decision. An offer adds the
second half: the exact terms, and the student's own answer.

**Selected** and **accepted an offer** are therefore two different facts, and the system counts them separately.

## 1. What it does

| Who | Can |
| --- | --- |
| Company | Release an offer to a selected applicant, see all its offers, revoke one that is still waiting, with a reason |
| Student | See own offers with all terms, accept or decline one before the deadline, with an optional reason for declining |
| TPO | See every offer, filter by company, branch, status and student, and see the totals. Read only |

Main rules:

- Only a SELECTED applicant can get an offer.
- An application has at most one active offer. "Active" means pending or accepted.
- The terms never change after the release. To correct something, the company revokes the offer and releases a new one.
- Active offers of a job never exceed its number of vacancies. A declined, expired or revoked offer gives its place back. A job
  from before vacancies existed (migration V6) gets no new offers until the company sets the number on the job's page.
- After a declined, expired or revoked offer, the company can release a new one. The old one stays as history.
- An accepted offer is final for both sides.
- The answer must arrive **before** the deadline. At the deadline itself the offer has expired.
- The application stays SELECTED, whatever the student answers. Whether a selected student can apply
  again is decided by the placement policy (Feature 7). By default they cannot.

## 2. State transitions

```text
              +--> ACCEPTED   student, before the deadline
              |
              +--> DECLINED   student, before the deadline
RELEASED -----+
(shown as     +--> REVOKED    company, before the deadline, with a reason
 "Pending")   |
              +--> EXPIRED    the system, from the deadline on
```

All four results are final. `OfferStatus.canMoveTo` holds this table in one place, and `Offer` has no setters: its
only ways to change are `accept`, `decline`, `revoke` and `expire`.

| Attempt | Answer |
| --- | --- |
| Any change to an offer that is already closed | 409, with the present state, such as "The company has revoked this offer" |
| Accept or decline at or after the deadline | 409 "The acceptance deadline has passed, so this offer has expired" |
| Release to an applicant who is not selected | 409 |
| Release while another offer is pending or accepted | 409 |

## 3. Database (migration 010)

The plan reserved number 009 for offers. The refinements of Feature 5 used it, so this one is 010.

One new table, `offers`. It starts empty.

| Column | Meaning |
| --- | --- |
| `application_id` | The selected application. Student, job and company are found through it |
| `job_title`, `annual_compensation`, `employment_type`, `work_location`, `joining_date`, `acceptance_deadline`, `additional_instructions` | The terms |
| `status` | One of the five states |
| `released_at`, `closed_at` | When it was released, and when it ended |
| `reason` | Of the student who declined (optional), or of the company that revoked (mandatory) |

**Design decisions**

| Decision | Reason |
| --- | --- |
| The terms are copied, not read from the job | If the company edits the job later, an old offer must still show what was promised |
| `NUMERIC(10, 2)` and `BigDecimal` for money | `double` cannot store every decimal amount exactly |
| No `student_id` or `company_id` in the table | They follow from the application. A second copy could contradict it |
| Partial unique index `unique_active_offer` | The database itself refuses a second active offer, but allows any number of old ones |
| CHECK constraints for dates, reason and closing time | Wrong rows are refused even if they come from `psql` |
| Applications keep the status SELECTED | The company's decision and the student's answer are separate facts |

**Audit log:** nobody presses a button when an offer expires. Migration 010 therefore allows `actor_id` and `actor_role`
to be empty in `audit_logs`, but only together. The name is then "System".

### Running it

**Take a backup first.** From `backend/`, with the backend stopped:

```bash
# 1. Backup
pg_dump -h localhost -U placement_user campus_placement > ~/campus_placement_backup_before_010.sql

# 2. Migrate (001 to 009 must have been run before)
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/010_offers.sql

# 3. Check. It should show the table with 7 CHECK constraints and unique_active_offer, and "0" offers.
psql -h localhost -U placement_user -d campus_placement -c "\d offers" -c "SELECT count(*) FROM offers"
```

No saved value changes. The commands to undo are at the end of the script. Undoing deletes every offer. It is refused once
the audit log contains a record of the system, because audit records are never deleted.

If the new backend starts before the migration, it stops with `missing table [offers]`.

## 4. API

**Company**

| Request | Purpose |
| --- | --- |
| `POST /api/company/applications/{applicationId}/offers` | Release an offer (201) |
| `GET /api/company/applications/{applicationId}/offers` | All offers of one applicant, newest first |
| `GET /api/company/offers`, `GET /api/company/offers/{id}` | Its own offers |
| `PATCH /api/company/offers/{id}/revoke` | `{"reason": "..."}`, mandatory |

```json
{
  "jobTitle": "Security Engineer",
  "annualCompensation": 1500000,
  "employmentType": "FULL_TIME",
  "workLocation": "Pune",
  "joiningDate": "2027-07-01",
  "acceptanceDeadline": "2027-03-01T17:30",
  "additionalInstructions": "Bring your original certificates"
}
```

`employmentType` is `FULL_TIME`, `INTERNSHIP`, `INTERNSHIP_THEN_FULL_TIME` or `CONTRACT`. The deadline is Indian time and must
be in the future. The joining date cannot be before the deadline.

**Student**

| Request | Purpose |
| --- | --- |
| `GET /api/students/me/offers`, `GET /api/students/me/offers/{id}` | Own offers |
| `PATCH /api/students/me/offers/{id}/accept` | Accept |
| `PATCH /api/students/me/offers/{id}/decline` | `{"reason": "..."}`, optional |

**TPO**

| Request | Purpose |
| --- | --- |
| `GET /api/tpo/offers?companyId=&branch=&status=&search=&page=0&size=20` | One page of offers. Every filter is optional |
| `GET /api/tpo/offers/summary` | The totals |
| `GET /api/tpo/offers/{id}` | One offer |

**Changed responses:** an applicant has `offerStatus` (the newest offer, or `null`), the student dashboard has `pendingOffers`,
and the TPO dashboard has `offers`.

| Status | When |
| --- | --- |
| 400 | A field is missing or wrong. `errors` names each field |
| 403 | Wrong role |
| 404 | The record does not exist or belongs to somebody else |
| 409 | The offer's or application's state does not allow it |

## 5. How it works

### Expiry is a fact, not an event

A task that runs once a minute is always a little late, and does not run at all while the backend is off. So correctness must
not depend on it. There are two layers:

1. **`Offer.statusAt(now)`** compares the deadline with the clock. Every read, filter, total and answer uses this rule.
   An overdue offer is EXPIRED at once, everywhere.
2. **`OfferExpiryWorker`** makes it permanent every 60 seconds. It saves EXPIRED, writes the audit record and tells both sides.
   After a downtime, the first run catches up.

`closed_at` of an expired offer is the deadline, not the moment when the task came by.

The company can release a new offer in the minute between the deadline and the task. `release` then closes the old one itself.

The time between two runs is `OFFER_EXPIRY_POLL_MS` (default `60000`).

### Releasing, in one transaction

1. Check the dates.
2. Lock the application, through the company of the signed-in user.
3. It must be SELECTED, without an active offer.
4. Save the offer, the audit record, the notification and the waiting email. All of them or none.

### Answering

Accept, decline and revoke use one method, `OfferService.close`: the offer is locked, the clock is read once, the state is
checked, then the change is saved with its audit record and notification.

## 6. Security and concurrency

**Who can do what**

- `SecurityConfig` allows each path only for its role. The TPO has no writing request at all.
- The user id always comes from the token. Every query for a company or student contains it, so another company's or student's
  offer is "not found" (404). A 403 would confirm that the id exists.
- The request has no company, student, status or time field. A client cannot invent them.
- Emails and notification texts do not contain the compensation.

**What happens at the same moment**

| Situation | Result |
| --- | --- |
| The student accepts while the company revokes | Both need the same row lock. The first one wins. The second waits, sees the new state and gets 409 |
| Accept and decline from two tabs, or a double click | Exactly one counts |
| Two releases for the same applicant | They wait for each other on the application. The second gets 409. The unique index is the last guard |
| The expiry task meets an offer that is being answered | It skips it (`SKIP LOCKED`) and looks again in the next run |
| Two copies of the backend run the task | Each takes different offers. Nobody is told twice |
| The answer waits for a lock until after the deadline | The clock is read **after** the lock, so it is refused |
| A student accepts two offers of different companies | They run one after the other, because accepting locks the student first |

The last row matters since Feature 7: a maximum of accepted offers is checked in `accept`, and two requests cannot both pass it.

**Lock order:** policy, student, job, drive, schedule, slot, booking request, application, interview, **offer**, user.

| Action | Locks, in order |
| --- | --- |
| Release | application, its active offer |
| Accept | policy (shared), student, offer |
| Decline, revoke | offer |
| Expiry task | overdue offers, without waiting |

## 7. Audit log and notifications

| Event | Audit record | Who is told | Email |
| --- | --- | --- | --- |
| Released | All terms | Student | Yes |
| Accepted | Status | Company | |
| Declined | Status and reason | Company | |
| Revoked | Status and reason | Student | Yes |
| Expired | Status, by "System" | Student and company | |

## 8. What the numbers mean

| Number | Definition |
| --- | --- |
| Total offers | Every offer ever released, including old ones. It is the sum of the five states |
| Pending | Released, and the deadline has not passed |
| Selected (students) | Distinct students with at least one SELECTED application |
| Accepted an offer (students) | Distinct students with at least one ACCEPTED offer |
| Selected, nothing accepted yet | The difference of the last two |

A student who declines one offer and accepts another counts as two offers, but as one student.

On the TPO dashboard, "Offers made" is now called **Selections**. It always counted selections, and the old name would be wrong next
to real offers.

## 9. Concepts used

| Concept | Where | Why |
| --- | --- | --- |
| State machine | `OfferStatus`, `Offer` | Impossible changes are refused in one place |
| Immutable fields | `@Column(updatable = false)`, no setters | Hibernate never writes the terms a second time |
| Pessimistic lock | `lockByStudentUser`, `lockByCompanyUser` | `SELECT ... FOR UPDATE` makes competing answers wait |
| `SKIP LOCKED` | `lockOverdue` | A background task never blocks a user |
| Partial unique index | `unique_active_offer` | Unique only among active offers |
| Injected `Clock` | `OfferService` | One place decides the time zone, whatever the server is set to |
| Specification | `OfferService.matching` | Builds the WHERE clause from the chosen filters, with bound parameters |
| `REPEATABLE_READ` | `getSummary` | Both queries see the same snapshot, so the totals agree |
| Flush | `release` | Hibernate writes inserts before updates. The old offer must be closed in the database first, or the unique index refuses the new one |

## 10. Tests

| Where | What |
| --- | --- |
| `OfferStatusTest` | Every allowed and forbidden change |
| `OfferApiTest` | Release, validation, history, answers, revoking, the deadline, the task, filters, totals, ownership, roles |
| `OfferConcurrencyTest` | Accept against revoke in both orders, many answers and releases at once, the task against a locked offer |
| `e2e/offers.test.mjs` | The whole process in a browser with three students, a page left open too long, the TPO's numbers, phone layout |

```bash
cd backend && ./scripts/test-isolated.sh
cd ../e2e && ./run.sh          # after the first one has finished
```

## 11. Try it by hand

You need one company and two students whom it has selected.

1. Run the migration, then start the backend and frontend.
2. As the **company**, open a selected applicant and choose "Release offer". Title, compensation and location come from the job.
3. Send the form without an employment type, then with a deadline in the past. Both are refused at the field.
4. Release it. The applicant's page now shows the offer as "Pending", and "Release offer" is gone.
5. As the **student**, open the notification or "My offers". Check the terms and accept.
6. As the company, open the offer. It is "Accepted", and there is no "Revoke offer".
7. Release an offer to the second student and let the student decline it with a reason. The company can read the reason
   and release a new offer. Both are in the applicant's history.
8. Open the new offer as the student and leave the page open. Revoke it as the company. Then accept it on the old page: it is
   refused, and the page shows the company's reason.
9. Release an offer with a deadline two minutes from now and wait. It is "Expired" at the deadline. About a minute later both sides
   get a notification.
10. As the **TPO**, open "Offers". Compare the two groups of numbers and try each filter.
11. Open the audit log with the record type "Offer". The expired one was done by "System".
12. As a student, change the number in the address to another student's offer. The page says "Offer not found".

## 12. Known limitations

- A student can accept offers of several companies, unless the placement policy sets a maximum (Feature 7).
- An acceptance cannot be taken back in the portal.
- A declined or revoked offer does not free the student: a selected student still cannot apply for other jobs. This is the
  default rule. The TPO can change it with the placement policy (Feature 7).
- There is no signed offer letter as a PDF, and no reminder before the deadline.
- There is one compensation number for each offer, without a split into fixed and variable pay. For an internship it is also per year.
- The company's own list loads all its offers at once. Only the TPO's list has pages.
- Students who were selected before this feature have no offer until the company releases one.

## 13. Interview questions

**Why is an offer a separate table and not two more application statuses?**
An application can have several offers over time, each with its own terms. The status could not keep that history. It would also mix
the company's decision with the student's.

**The background task runs once a minute. Can a student accept in the 30 seconds after the deadline?**
No. Accepting compares the deadline with the clock. The task only saves what is already true.

**The student accepts and the company revokes at the same instant. What happens?**
Both transactions ask for the same row lock. PostgreSQL gives it to one of them. The other waits for the commit, then reads the new
state and is refused with 409. There is a test for both orders.

**Why a pessimistic lock and not a version number?**
Both would work. With a lock, the second user gets a clear reason, such as "already revoked". A version conflict only says that
something changed. The lock is held for a few milliseconds, so waiting costs almost nothing.

**Why is the clock read after the lock?**
A request can wait for a lock. If the time were read before, an answer could be saved after the deadline with a time from
before it.

**You already check for an active offer. Why the unique index?**
The check gives a readable message. The index is a guarantee, even for a bug in the code or a row added in `psql`.

**What is a partial index?**
An index over only the rows that match a condition. Here it makes `application_id` unique among active offers and ignores old ones.

**What does `SKIP LOCKED` do?**
The query leaves out rows that another transaction has locked, instead of waiting. Two copies of the task therefore share the work.

**Why are the terms copied from the job?**
An offer is an agreement at one moment. If it pointed to the job's salary, editing the job would change an accepted agreement.

**How does the policy module connect to this?**
`accept` locks the policy, the student and then the offer. The check of the maximum comes after the locks and before the change, so it stays true until the commit.
