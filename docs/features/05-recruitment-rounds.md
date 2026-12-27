# Feature 5: Multi-round recruitment

A company plans the rounds of a job, invites the shortlisted applicants, records attendance and results, and publishes them.
Tests take place outside the portal. The portal manages schedules, attendance and results. It has no online exam, compiler,
proctoring or question bank.

Rounds are optional. A job without rounds works exactly as before.

## 1. What it does

| Who | Can |
| --- | --- |
| Company | Add, edit, order and delete rounds. Open a round, record results one by one or in bulk, publish them. Cancel an open round, correct a published result. Shortlist or select many applicants at once |
| Student | See the whole process of an application: schedules, instructions, venues, and own published results |
| TPO | Follow the numbers of every job and round, without changing anything |

**Round types:** aptitude, technical MCQ, coding, group discussion, technical interview, HR interview, custom.

**Rules**

| Rule | Reason |
| --- | --- |
| One round of a job is open at a time, and rounds run in order | A later round can never start before an earlier one is decided |
| A mandatory round cannot be skipped. An optional one is skipped if the company opens a later round | Prevents bypassing |
| Opening a round needs a future date, time and mode. Interview rounds do not, because each interview has its own | Students must know when and where |
| Results can be recorded from the scheduled time on | Nobody can fail before the test |
| Saving tells nobody. Publishing tells everybody. Afterwards a result changes only by a correction with a reason | The company can check first, and later changes leave a trace |
| An open round can be cancelled with a reason. A mandatory one is always held again | Prevents bypassing by cancelling |
| Every candidate still in the process needs a result before publishing | Nobody is forgotten |
| Not passing a mandatory round rejects the application, at the moment of publishing | One clear consequence |
| Not passing an optional round changes nothing | That is what optional means |
| Selection needs a published pass in every mandatory round | The main rule of this feature |
| After the first round is opened, rounds cannot be added, deleted, moved, renamed or redefined | All candidates go through the same process |

## 2. State transitions

**Round**

```mermaid
stateDiagram-v2
    [*] --> PLANNED: added
    PLANNED --> OPEN: opened, candidates invited
    PLANNED --> SKIPPED: optional, and a later round is opened
    OPEN --> PUBLISHED: results published
    OPEN --> CANCELLED: cancelled with a reason
    CANCELLED --> PLANNED: a new round replaces it (always, if mandatory)
    PUBLISHED --> [*]
    SKIPPED --> [*]
```

**Result of one candidate**, while the round is OPEN:

| Status | Meaning | Counts as attended | Enough to publish |
| --- | --- | --- | --- |
| PENDING | Nothing recorded | No | No |
| PRESENT | Took part, result not decided | Yes | No |
| PASSED | | Yes | Yes |
| FAILED | | Yes | Yes |
| ABSENT | | No | Yes |

Any change between them is allowed until publication. Afterwards only a correction can change PASSED, FAILED or ABSENT into
another one of these three (section 5).
Attendance and result are one value, so "absent, but passed" cannot exist.

**Application**

| Event | APPLIED | SHORTLISTED |
| --- | --- | --- |
| Company shortlists. No mandatory round is finished yet | SHORTLISTED. Joins the open round, if there is one | |
| Company shortlists. A mandatory round is already finished | Refused | |
| Mandatory round published, result PASSED | | Stays SHORTLISTED |
| Mandatory round published, result FAILED or ABSENT | | REJECTED |
| Optional round published, any result | | Stays SHORTLISTED |
| Open round cancelled | | Stays SHORTLISTED |
| Published result of a mandatory round corrected from PASSED | | REJECTED |
| The same corrected to PASSED | | REJECTED goes back to SHORTLISTED, if this round had ended the application |
| Company selects, all mandatory rounds passed and published | | SELECTED |
| Company selects, otherwise | | Refused |
| Company rejects, or student withdraws | REJECTED, WITHDRAWN | The same, at any time |

**What the student sees**

| State | When |
| --- | --- |
| Upcoming | The round is planned, or the student is not shortlisted yet |
| You are invited | The round is open and its time has not come |
| Waiting for the result | The time has come. This depends on the clock only, never on saved results |
| Passed, Not passed, Absent | Published |
| Did not take part | The application ended before a result |
| Not held | The company skipped an optional round |
| Cancelled | With the company's reason. It is not counted in "n of m rounds finished" |

## 3. Database (migrations 008 and 009)

**008** creates the rounds:

| Change | Meaning |
| --- | --- |
| New table `recruitment_rounds` | Job, order, type, name, mandatory, instructions, schedule, status, times of opening and publishing |
| New table `round_results` | One candidate in one round: status, internal feedback, version |
| `interviews.round_id` | The round an interview belongs to. Empty for jobs without rounds |

**009** adds cancelling and correcting:

| Change | Meaning |
| --- | --- |
| `recruitment_rounds.cancelled_at`, `cancel_reason` | Filled in for cancelled rounds, and only for them |
| `recruitment_rounds.replaces_round_id` | The cancelled round that this one repeats |
| `round_results.ended_application` | True if this result ended the application. Only then may a correction reopen it |
| New table `result_corrections` | History: old result, new result, reason, time |

For results published before 009, `ended_application` is filled in from the audit log.

**What the database itself guarantees**

| Constraint | Prevents |
| --- | --- |
| Unique `(round_id, application_id)` | Two results for one candidate |
| Unique `job_id WHERE status = 'OPEN'` | Two open rounds of one job |
| Unique `(job_id, sequence_number)`, checked at the commit | Two rounds with the same number |
| Unique `(job_id, lower(name))`, except for cancelled rounds | Two active rounds with the same name |
| Unique `replaces_round_id` | Two replacements of one round |
| `chk_round_times` | A cancelled round without a reason |
| `chk_correction_status` | A correction that changes nothing, or to PENDING |
| `chk_round_skipped` | Skipping a mandatory round |
| Foreign key `(round_id, application_id)` of `interviews` | An interview in a round in which the student does not take part |

### Running it

From `backend/`, with the backend stopped:

```bash
# 1. Backup
pg_dump -h localhost -U placement_user campus_placement > ~/campus_placement_backup_before_009.sql

# 2. Migrate (005, 006 and 007 must have been run before). Leave out 008 if you have run it already
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/008_recruitment_rounds.sql
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/009_round_corrections.sql

# 3. Check
psql -h localhost -U placement_user -d campus_placement -c "\d recruitment_rounds" -c "\d round_results" -c "\d result_corrections" -c "\d interviews"
```

No saved value changes. The commands to undo are at the end of each script. Undo 009 before 008. Undoing 008 forgets
every round and round result. Undoing 009 forgets the history of corrections, and is refused if a round was already cancelled.

If the new backend starts before the migration, it stops with a `missing table` or `missing column` message.

## 4. API

Company, below `/api/company/jobs/{jobId}`:

| Method and path | Result |
| --- | --- |
| `GET /rounds` | The whole process with numbers, and why a round cannot be opened yet |
| `POST /rounds` | Adds a round at the end |
| `PUT /rounds/{id}` | Edits it. After the start only schedule and instructions |
| `DELETE /rounds/{id}` | Deletes it and closes the gap in the order |
| `PATCH /rounds/order` | `{ "roundIds": [3, 1, 2] }`, every round once |
| `PATCH /rounds/{id}/open` | Invites the candidates |
| `GET /rounds/{id}/candidates` | Candidates with result, feedback, version and interviews |
| `PATCH /rounds/{id}/results` | `{ "results": [{ "applicationId", "status", "feedback", "version" }] }`, one or up to 1,000 |
| `PATCH /rounds/{id}/publish` | Publishes the results and tells the students |
| `PATCH /rounds/{id}/cancel` | `{ "reason", "replace" }`. `replace` matters only for an optional round |
| `PATCH /rounds/{id}/results/{applicationId}/correct` | `{ "status", "reason", "version" }`, one published result |
| `PATCH /applications/shortlist`, `PATCH /applications/select` | `{ "applicationIds": [1, 2] }`, up to 1,000 |

Others:

| Method and path | Role | Result |
| --- | --- | --- |
| `GET /api/students/me/applications/{id}/rounds` | Student | The own timeline. An empty list for a job without rounds |
| `GET /api/tpo/recruitment` | TPO | Every job with rounds |
| `GET /api/tpo/recruitment/{jobId}` | TPO | Numbers of each round |

The existing endpoints for interviews, shortlisting and selecting keep their form. Only their rules know about rounds now.

| Status | When |
| --- | --- |
| 400 | A field is missing or invalid, or an applicant is listed twice |
| 403 | Wrong role |
| 404 | The job, round or application does not exist, or belongs to someone else |
| 409 | Not possible in this state, or somebody else was faster. The message says why |

## 5. How it works

| Class | Job |
| --- | --- |
| `RoundSetupService` | Planning: add, edit, order, delete |
| `RoundService` | Running: open, record, publish, cancel |
| `RoundCorrectionService` | Corrects one published result, after checking what depends on it |
| `RoundGate` | Answers the application and interview modules: may this applicant be selected, may this interview be scheduled? |
| `RoundProgressService` | What the student and the TPO may see |

### Interview rounds use the interview module

There is no second interview table or form. While an interview round is open, the company schedules interviews as before, and the
backend links them to that round. Only one round is open, so there is no choice to make and none to manipulate.

| Result | Needs |
| --- | --- |
| PRESENT, PASSED, FAILED | A completed interview in this round, and none still scheduled |
| ABSENT | An interview in this round whose time has passed, and none completed or still to come |

After a result is recorded, the interview cannot change until the result is set back to pending. Publishing cancels an
interview that an absent candidate missed.

### Publishing, in one transaction

1. Lock the job, then all applications of the round.
2. Leave out candidates whose application has ended. Refuse if somebody else has no result.
3. Mark the round as published.
4. Write the audit record and one notification for each candidate.
5. Mandatory round: reject everybody who did not pass, and cancel their scheduled interviews.

If any step fails, nothing has happened. A rejected candidate gets one message about the round, not a second one about the application.

### Saving many results is all or nothing

If one row is refused, no row is saved, and the message names the first problems. The company never has to find out which half
of a list went through. The page keeps everything that was typed.

### Shortlisting many applicants

Earlier, 100 applicants needed 100 clicks before the first round could start. The applicants page of a job now has checkboxes. This is
all or nothing too.

### Cancelling an open round

1. Lock the job and the applications of the round.
2. Mark the round as CANCELLED, with the reason. Saved results stay in the database, but nobody but the company sees them, and they
   count for nothing.
3. Mandatory round, or an optional one if the company wants it: add the same round directly after it, without a date.
4. Cancel the interviews of the round that are still scheduled. These students also get the usual email.
5. Tell every candidate the reason and whether the round will be held again. Write the audit records.

**Why nobody can bypass a mandatory round this way:** the replacement is mandatory too and cannot be deleted, renamed or made
optional, because the process has started. Later rounds and the selection wait for it. The company only sets a new date and opens it.
Just moving the date does not need a cancellation: an open round can be edited until attendance is recorded.

### Correcting a published result

Students and later rounds may have relied on the old result. So the correction is refused if something was built on it:

| Correction in a mandatory round | Refused if | Otherwise |
| --- | --- | --- |
| PASSED to FAILED or ABSENT | The applicant is selected, or has a published result in a later round, or takes part in the open one | The application is rejected |
| FAILED or ABSENT to PASSED | A later mandatory round is published, or the open one (not an interview round) has already taken place, or the application ended for another reason | The application is SHORTLISTED again, and joins the open round |
| FAILED to ABSENT, or back | | Only the result changes |

In an optional round only the result changes, because nothing depends on it. In every case the correction is refused if the
applicant has withdrawn, never got a result, or if the interviews of the round contradict the new result.

**The way out:** if only an open later round is in the way, the company can cancel that round first. Its replacement starts with the
corrected list. The message says so. A selection cannot be taken back.

The student is told the old and the new result and what it means, also by email. The reason is internal. The company sees it below the
result, and the TPO in the audit log.

### Selecting many applicants

Checkboxes are shown for applicants with `readyToSelect`: shortlisted, with a published pass in every mandatory round. The backend
does not trust this. After taking the locks it checks every applicant again. If one does not qualify, nobody is selected, and the
message names who and why.

## 6. Security and concurrency

**Who sees what**

- Every company query contains the company from the token. Another company's job or round gives 404.
- `StudentRoundResponse` has no field for attendance, feedback or saved results. A test compares the answer before and
  after saving results: it is exactly the same.
- The link of an online round is sent only to invited students.
- The TPO sees attendance at once, but passed and failed only after publication. The TPO never sees feedback.
- The TPO can also read the audit log. So saving results records **whose** result changed, not to what.

**Locks**

The job row is the one lock for the whole process of a job.

| Action | Locks, in order |
| --- | --- |
| Add, edit, order or delete rounds, save results | job (exclusive) |
| Open, publish or cancel a round | job (exclusive), applications by id (exclusive), interviews |
| Correct a result | job (exclusive), application (exclusive), interviews |
| Shortlist | job (shared), application (exclusive) |
| Select one or many | students by id (exclusive), job (shared), applications by id (exclusive) |
| Schedule, reschedule, complete or cancel an interview | job (shared), application (exclusive), interview (exclusive) |

This fits into the order of the whole project (policy, student, job, drive ... application, interview, offer).

| At the same moment | Result |
| --- | --- |
| Save and publish | One waits. A save after the publication is refused |
| Withdraw and publish | Whoever is first wins. A withdrawn application stays withdrawn |
| Select and publish | Selecting waits, and then sees the published result |
| Shortlist and open | The applicant takes part in either case, exactly once |
| Two people save the same candidate | The second one gets "was changed by someone else", because the version is old |
| Two clicks on Open, Publish, Cancel or Correct | One succeeds. Nobody is notified twice |
| Cancel and publish | One waits, and is then refused |
| Correct and select | Whoever is first wins. Nobody is selected with a corrected failure |
| Two overlapping bulk selections | One succeeds. No deadlock, because of the fixed order |

**Why a lock and a version?** The lock orders two requests that arrive together. It cannot know that a page was
loaded ten minutes ago. The version can.

## 7. Audit log and notifications

| Audit action | Contains |
| --- | --- |
| `ROUND_ADDED`, `ROUND_UPDATED`, `ROUND_DELETED`, `JOB_ROUNDS_REORDERED` | The changed fields. A link is only "Hidden" |
| `ROUND_OPENED`, `ROUND_SKIPPED` | Status, number of candidates |
| `ROUND_RESULTS_SAVED` | Roll numbers of the changed results, without the results |
| `ROUND_RESULTS_PUBLISHED` | How many passed, failed and were absent |
| `APPLICATION_REJECTED` | With the reason "The results of ... were published" or "The result of ... was corrected" |
| `ROUND_CANCELLED` | Reason, number of candidates, whether it is replaced. The replacement has its own `ROUND_ADDED` |
| `ROUND_RESULT_CORRECTED` | Old and new result, reason, applicant |
| `APPLICATION_REOPENED` | After a correction to PASSED |

| Notification | To | When |
| --- | --- | --- |
| `ROUND_OPENED` | Invited candidates | A round is opened, or somebody is shortlisted while it is open |
| `ROUND_CHANGED` | Candidates of an open round, or shortlisted applicants before that | Date, mode, venue, link or instructions changed |
| `ROUND_RESULT_PUBLISHED` | Candidates of the round | Results are published |
| `ROUND_CANCELLED` | Candidates still in the process | A round is cancelled |
| `ROUND_RESULT_CORRECTED` | The one student | A published result is corrected. Also by email |

Except for the last one, they appear in the application only, not by email. One round can have hundreds of candidates, and a normal mail account has a
daily limit. Interviews are still emailed. To email a type, change `IN_APP_ONLY` to `EMAIL` in `NotificationType`.

## 8. Numbers for the TPO

| Number | Definition |
| --- | --- |
| Candidates | Everybody who was invited to the round |
| Attended | PRESENT, PASSED and FAILED. The percentage is attended / (attended + absent) |
| Not recorded | PENDING |
| Qualified | PASSED, after publication. The percentage is passed / (passed + failed + absent) |
| Eliminated | FAILED and ABSENT of a mandatory round, after publication. Always 0 for an optional round |

## 9. Concepts used

| Concept | Where | In simple words |
| --- | --- | --- |
| State machine | `RoundStatus.canMoveTo` | A list of allowed moves. Everything else is refused |
| Pessimistic lock | `findOwnedForUpdate` | The others wait |
| Optimistic lock | `RoundResult.version` | Nobody waits, but an old copy is noticed |
| Shared and exclusive lock | `RoundGate` | Many may read "is the round open?", but nobody can open it meanwhile |
| Deferred constraint | `unique_round_sequence` | Checked at the commit, so two rounds can swap numbers |
| Partial unique index | `unique_open_round` | Unique only among the open rounds |
| Composite foreign key | `fk_interview_round` | Two columns must match the same row |
| `Propagation.MANDATORY` | `RoundGate` | Works only inside the caller's transaction, because it relies on the caller's locks |
| `not exists` | `findNotPassed` | Rounds for which there is no pass |
| Correlated `unnest` | `NotificationService.sendEach` | One SQL statement, with an own link for each student |

## 10. Tests

| Where | What |
| --- | --- |
| `RoundStatusTest` | Every allowed and forbidden move |
| `RoundApiTest` | Planning, order, opening, bulk results, publishing, effects on applications, interview rounds, privacy, access of every role, TPO numbers, jobs without rounds |
| `RoundChangesApiTest` | Cancelling and replacing, every allowed and refused correction, bulk selection, access of every role |
| `RoundConcurrencyTest` | Every pair from section 6, and random mixtures |
| `e2e/rounds.test.mjs` | The whole process with a company, three students and the TPO, and phone layouts |

```bash
cd backend && ./scripts/test-isolated.sh
cd ../e2e && ./run.sh          # after the first one has finished
```

## 11. Try it by hand

You need a published job with two or three applicants.

1. Run the migrations, then start the backend and frontend.
2. As the **company**, open the job and choose "Recruitment rounds". Add "Aptitude" (mandatory, offline, a date **a few minutes from
   now**) and "HR interview" (mandatory, no date). Move them up and down.
3. Open the applicants of the job. Tick them and shortlist them together.
4. In the rounds, open "Aptitude". Add and Delete disappear.
5. As a **student**, look at the bell and at the application. It says "You are invited", with venue and instructions.
6. As the **company**, choose "Record results" and save one. Before the scheduled time, this is refused with the time.
7. After that time, tick all, mark them as passed, change one to failed with a feedback, and save.
8. As that **student**, reload: it says "Waiting for the result", and nothing about a failure.
9. As the **TPO**, open "Recruitment progress". Attendance is visible. Qualified says "Not published".
10. As the **company**, publish. The failed student is now rejected and sees "Not passed", without the feedback.
11. Try to select the other student. It is refused, because the HR interview is missing.
12. Open "HR interview", schedule an interview, complete it after its time, record "Passed", publish and select.
13. Open the rounds page in two tabs. Save a result in one, then change the same one in the other. The second is refused.
14. **Cancel:** open a mandatory round and cancel it with a reason. The same round appears below it. As a student, read the reason.
    Set a new date and open it.
15. **Correct:** in a published round, choose "Correct" for a failed student, set "Passed" and give a reason. The student is
    shortlisted again. Then correct somebody who is already selected. It is refused.
16. **Select many:** open the applicants of the job, tick those who passed everything, and select them together. The others have no
    active checkbox.
17. Open a job that already has an interview from before. Rounds cannot be added, and everything works as earlier.

## 12. Known limitations

- **A selection cannot be taken back,** so a result that it depends on cannot be corrected any more.
- A correction does not restore interviews that were cancelled when the application ended.
- Results are corrected one at a time. The internal feedback cannot be changed after publishing.
- A published round cannot be cancelled as a whole.
- The replacement of a cancelled round starts with all candidates and without the results recorded before.
- The interviews of an interview round are scheduled one by one.
- No marks or cut-offs. Only passed or failed, and free text for the company.
- There is one session per round. Two groups at different times need two rounds, or a note in the instructions.
- The dates of different rounds are not compared with each other.
- Round messages are not emailed, except for corrected results and cancelled interviews.
- A job that already has interviews or a selected applicant cannot switch to rounds.
- The company sees the feedback of a round on the round's page, not on the applicant's page.

## 13. Interview questions

1. **Why does a round have a status, when it already has a date?**
   A date says what is planned. The status says what really happened, and decides what is allowed now.
2. **How do you prevent somebody from skipping a mandatory round?**
   A round opens only if no other is open and no earlier mandatory one is planned. The invitation takes only applicants who
   passed the earlier ones. Selection checks all of them again.
3. **Why is the selection check in the backend, if the page could hide the button?**
   Anybody can send a request without the page. The page only makes things comfortable.
4. **What happens if a student withdraws while you publish?**
   Both need the application row, so one waits. If the withdrawal was first, publishing leaves it alone. If not, it is refused.
5. **Why do you lock the job and not the round?**
   The rules are about all rounds together, for example "only one is open". One lock for the process is easier to reason about.
   The cost is small, because each change takes milliseconds.
6. **Why do you need optimistic locking on top?**
   Two people can load the same page. The lock would only put their saves in order, and the second would silently overwrite the first.
7. **How do you make sure that unpublished results do not leak?**
   The student's response has no such field. The state is calculated from the publication and the clock. The TPO's numbers and
   the audit log leave them out too.
8. **Why all or nothing for bulk results?**
   A half-saved list is hard to check. After an error, the company can correct one row and send the same list again.
9. **How do rounds and interviews work together without duplicate code?**
   An interview has an optional link to a round. The interview service asks `RoundGate` one question and otherwise works as before.
10. **Why is the unique constraint for the order deferred?**
    Swapping rounds 1 and 2 needs two updates. In between, two rounds have the same number. It is checked at the commit.
11. **What is the risk of locking many applications, and what do you do?**
    A deadlock, if two transactions lock the same rows in a different order. They are always locked by id, after the job.
12. **How does a job without rounds keep working?**
    `RoundGate` finds no rounds and allows everything. The older tests for applications and interviews still pass.
13. **Could a company cancel a mandatory round to let everybody through?**
    No. The backend always adds a replacement, whatever the request says. And the selection check accepts a cancelled mandatory round
    only if another round replaces it. That one has to be passed.
14. **Why a new round instead of setting the old one back to planned?**
    The history stays true: this round was opened, and cancelled for this reason. Its old results cannot be mixed up with new ones.
15. **A result was wrong, but the student already took part in the next round. What now?**
    The correction is refused, because the next round depends on it. If that round is still open, the company cancels it, corrects the
    result, and holds it again. I prefer a clear refusal to a chain of automatic changes that nobody expects.
16. **How do you know that a correction may reopen a rejected application?**
    The result remembers whether it ended the application. If the company rejected it for another reason, a correction does not change that.
17. **`readyToSelect` is already in the response. Why check again?**
    The page may be old, or the request may not come from the page. The value is only for showing buttons. The decision is made after the locks.
