# Feature 7: Configurable placement policies

One rule used to be fixed in the code: a selected student can never apply again. Every college has its own version of this rule, and
it can change during a season. Now the placement office sets it on a page, and nobody has to change the program.

**The default values are the old rule.** Nothing changes until the TPO saves a different policy. The defaults and examples
are technical starting values. They are not an official policy of any institute.

## 1. The settings

| Setting | Choices | Default |
| --- | --- | --- |
| A student counts as **placed** from | Final selection by a company, or acceptance of an offer | Selection |
| Placed students can apply for | No more jobs, dream jobs only, or any job | No more jobs |
| Dream job: minimum salary | An amount per year | Not used |
| Dream job: minimum increase | Percent above the best accepted package | Not used |
| Maximum accepted offers per student | 1 to 20, or no limit | No limit |
| Verified profile | Required to apply, or not | Required |
| Batches that can apply | Graduation years, or every batch | Every batch |

### Examples

| Policy | Situation | Result |
| --- | --- | --- |
| From selection, no more jobs | Company A selects Ravi. Ravi declines the offer | Ravi is placed and cannot apply |
| From acceptance, no more jobs | The same | Ravi is not placed and can apply |
| From acceptance, no more jobs | Ravi has two offers waiting and accepted none | Ravi is not placed and can apply |
| Dream jobs, at least ₹10,00,000 | Ravi is placed. A job pays ₹12,00,000 | Ravi can apply |
| Dream jobs, 50% more | Ravi accepted ₹8,00,000. A job pays ₹11,00,000 | Refused. 50% more is ₹12,00,000 |
| At most 1 accepted offer | Ravi accepted one and has another one waiting | Accepting is refused. Declining works |
| Verification not required | Sita's profile is waiting for review | Sita can apply |
| Verification not required | The TPO returned Sita's profile | Sita cannot apply, because the profile has a known mistake |

### What each state of an offer means

| Student | Placed, if from selection | Placed, if from acceptance |
| --- | --- | --- |
| Selected, no offer yet | Yes | No |
| Offer waiting | Yes | No |
| Offer accepted | Yes | **Yes** |
| Only declined, expired or revoked offers | Yes | No |

## 2. Decision flow

**Applying** (`EligibilityService.check`)

```text
Is the job open? ---------------------------- no --> "This job is not open for applications"
Is the student placed, by the chosen start?
   no  --> go on
   yes --> no more jobs  ------------------------> refused
           dream jobs    --> salary high enough? -> no: refused, with both amounts
           any job       --> go on
Accepted offers below the maximum? ---------- no --> refused
Is the batch included? ---------------------- no --> refused
Is the profile verified, or waiting and allowed? no --> refused
Does the student meet the job's own rules? -- no --> refused, with each reason
Apply
```

If the policy refuses, the student sees only the policy's reasons, because nothing in the profile would help. The breakdown below still lists
every rule.

**Accepting an offer** (`OfferService.accept`)

```text
Is this offer still waiting? ---------------- no --> "This offer is already ..."
Accepted offers below the maximum? ---------- no --> "You have already accepted 1 offer. ..."
Accept
```

Only the maximum is checked here. Dream conditions decide about applying, not about accepting.

## 3. Settings that contradict each other

| Combination | Why it is refused |
| --- | --- |
| Dream jobs without any condition | Every job, or none, would be a dream job |
| A dream condition without dream jobs | It would have no effect, and somebody could think it does |
| A minimum increase, with restrictions from selection | A selected student may have no accepted package to compare with |
| From acceptance, placed students can apply, at most 1 accepted offer | They could apply, but never accept |

"Placed students can apply" and "dream policy" are one setting with three values and not two switches. So the contradiction
"placed students cannot apply" together with "dream jobs are allowed" cannot even be written down.

The rules are checked three times: in the form (quick help), in `PlacementPolicyService` (the real check) and by CHECK constraints (even for `psql`).

## 4. What a change affects

| | Effect |
| --- | --- |
| New applications | The new policy, also from a page that was opened before |
| Applications already sent | None. Rounds, shortlisting, selection and releasing offers go on |
| Offers waiting for an answer | They stay. The maximum is checked when the student accepts |
| Accepted offers | None, even if a student now has more than the new maximum |

A policy looks forward only. Taking back an accepted offer because of a later rule would break an agreement.

## 5. Database (migration 011)

| Table | Content |
| --- | --- |
| `placement_policies` | Exactly one row, with the settings, a version, and who changed it last |
| `placement_policy_years` | The chosen batches. No row means every batch |

**Design decisions**

| Decision | Reason |
| --- | --- |
| One row and not one row for each version | The system needs only the present policy. The audit log already keeps the history |
| `CHECK (id = 1)` | A second policy could never be added by mistake |
| The migration inserts the row | The program needs no special case for "no policy yet" |
| Typed columns and not a table of names and values | The database can check types and combinations |

### Running it

**Take a backup first.** From `backend/`, with the backend stopped:

```bash
# 1. Backup
pg_dump -h localhost -U placement_user campus_placement > ~/campus_placement_backup_before_011.sql

# 2. Migrate (001 to 010 must have been run before)
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/011_placement_policies.sql

# 3. Check. It should show one row: SELECTION, NO_JOBS, no limit, verification required.
psql -h localhost -U placement_user -d campus_placement -c "SELECT * FROM placement_policies"
```

No existing row changes. The commands to undo are at the end of the script. Undoing forgets the settings, and the previous backend uses the
old fixed rule again.

If the new backend starts before the migration, it stops with `missing table [placement_policies]`.

## 6. API

| Request | Who | Purpose |
| --- | --- | --- |
| `GET /api/tpo/placement-policy` | TPO | The policy, with its version, last change and editor |
| `PUT /api/tpo/placement-policy` | TPO | Replace the settings |
| `GET /api/students/me/placement-policy` | Student | The policy, the own selections and offers, whether they mean "placed", and why no further offer can be accepted |

```json
{
  "version": 0,
  "placementStartsAt": "OFFER_ACCEPTANCE",
  "placedStudents": "DREAM_JOBS",
  "maximumAcceptedOffers": 2,
  "dreamMinimumSalary": 1000000,
  "dreamMinimumIncrease": 50,
  "verificationRequired": true,
  "graduationYears": [2027]
}
```

`placedStudents` is `NO_JOBS`, `DREAM_JOBS` or `ANY_JOB`. `null` means "no limit" or "not used". An empty list means every batch.

| Status | When |
| --- | --- |
| 400 | A setting is invalid or contradicts another one. `errors` names the fields |
| 403 | Not the TPO |
| 409 | Somebody changed the policy after the page was opened. For accepting an offer: the maximum is reached |
| 422 | Applying is refused, with the exact reasons |

**Changed responses:** `eligibility` has the new field `policyRestricted`. It is true when the policy itself refuses the job. `placed` now follows
the policy. The breakdown can contain the new rules `ACCEPTED_OFFERS`, `DREAM_SALARY`, `DREAM_INCREASE` and `PLACEMENT_BATCH`.

## 7. How it works

| Class | Task |
| --- | --- |
| `PlacementPolicy` | The settings, and what they mean: `isPlaced`, `isAcceptanceLimitReached`, `includesBatch` |
| `PlacementStanding` | Facts about one student: selections, and offers in each state. It contains no opinion |
| `PolicyGate` | The only way for other modules to get both. It also locks the policy |
| `EligibilityService` | Still the only place that decides about applying |
| `PlacementPolicyService` | Showing and changing the policy |

Facts and rules are separate. "Ravi has 1 accepted offer" is a fact from the database. "So Ravi is placed" depends on the policy.
This is why a changed policy works at once: nothing like a `placed` column has to be updated for every student.

The job list, the job page, applying, and the announcement of a new job all call the same `check`. So a new job is announced
only to students who can apply under the present policy.

A dream job is recognised by its **advertised** salary, because no offer exists yet. The increase is calculated from the best accepted offer.

## 8. Security and concurrency

- `SecurityConfig` allows only the TPO to read and change the policy, and only with `GET` and `PUT`. A student can read it through an own address, without the
  editor's name.
- The browser hides buttons only for convenience. Applying and accepting always check again.
- The user id comes from the token. A student can never read the situation of another one.

**Lock order:** **policy**, student, job, drive, schedule, slot, booking request, application, interview, offer, user.

| Action | Lock on the policy | Then |
| --- | --- | --- |
| Apply | Shared | student (shared), job (shared), drive (shared) |
| Accept an offer | Shared | student (exclusive), offer (exclusive) |
| Change the policy | Exclusive | |

Shared locks do not block each other, so hundreds of students can still apply at the same time. Only a change of the policy waits for them.

| Situation | Result |
| --- | --- |
| A student accepts six offers at once, and two are allowed | Exactly two count. The lock on the student makes the requests run one after the other |
| A student applies while the TPO changes the policy | Either the application was first and counts by the old policy, or it waits and is checked by the new one. Never a mix |
| The same for accepting | The same |
| Two officers save from the same page | The first one wins. The second gets 409 and sees the present policy |
| A company selects a student who is applying elsewhere | As before: applying waits for the selection |

## 9. Audit log and notifications

Every change is recorded as "Placement policy changed", with only the settings that differ, before and after. Saving the same values again records nothing.

Only students for whom the change makes a difference now are told, in the application and not by email:

| Changed | Who is told |
| --- | --- |
| Start, placed students, dream conditions, maximum | Students whom a company has selected |
| Verification | Students whose profile is waiting for review |
| Batches | Students of the years that were added or removed |

Everybody else can always read the policy under "Placement policy".

## 10. Concepts used

| Concept | Where | Why |
| --- | --- | --- |
| Configuration as data | `placement_policies` | The rule changes without a new version of the program |
| Separating facts from rules | `PlacementStanding`, `PlacementPolicy` | The same facts can be judged by another policy |
| Making invalid states impossible | `PlacedStudentRule` | One value with three choices instead of two switches |
| Shared and exclusive row locks | `findForShare`, `findForUpdate` | Many readers, one writer |
| Optimistic check with a version | `PolicyRequest.version` | A person can look at a page for minutes. No lock may be held that long |
| Conditional aggregation | `OfferRepository.STANDING` | One query counts every state of the offers |
| `BigDecimal` and `RoundingMode.CEILING` | `checkDream` | A percentage of money is calculated exactly, and never rounded below the minimum |

## 11. Tests

| Where | What |
| --- | --- |
| `EligibilityServiceTest` | Every setting, exact limits and messages, without a database |
| `PolicyApiTest` | Defaults, contradictions, old pages, roles, every state of an offer, the maximum, ongoing recruitment, history, who is told |
| `PolicyConcurrencyTest` | Many acceptances at once, a change next to applying and accepting in both orders, two officers |
| `e2e/policies.test.mjs` | The whole story in a browser, also with pages that were opened before a change |

```bash
cd backend && ./scripts/test-isolated.sh
cd ../e2e && ./run.sh          # after the first one has finished
```

## 12. Try it by hand

You need a company with a job for ₹8,00,000, one for ₹11,00,000 and one for ₹20,00,000, and a verified student whom it has selected for the first job.

1. Run the migration, then start the backend and frontend.
2. As the **TPO**, open "Placement policies". It says "Never changed".
3. As the **student**, open the ₹20,00,000 job. It is refused, because you are placed.
4. As the TPO, choose "Dream jobs only" and press "Review changes". The form asks for a condition.
5. Enter an increase of 50. The form explains that this needs restrictions from acceptance. Change the start, and set the maximum to 2.
6. Review, read the list of changes and save. The page shows when and by whom.
7. As the student, open the notification. You do not count as placed any more, and every job is open.
8. As the company, release an offer of ₹8,00,000. As the student, accept it.
9. Open the ₹11,00,000 job: refused, with the calculation. Open the ₹20,00,000 job: you can apply.
10. For the maximum, get a second offer. Keep its page open as the student. As the TPO, choose "No more jobs" and a maximum of 1. Then accept on the old page:
    it is refused with the reason, and declining still works.
11. Open the TPO page in two tabs. Save a change in one, then another one in the other. The second is refused.
12. Choose a different batch only, and open a job as a student who is not placed.
13. Press "View history" to see every change. Set the policy that you want to keep.

## 13. Known limitations

- There is one policy for everybody. Different rules for single branches or batches are not possible. The batches only decide who can apply.
- A dream job depends on the salary only. There is no list of dream companies.
- The salary of the job counts for a dream job. The later offer can be lower.
- With restrictions from acceptance, a student can send many applications before accepting. They all stay valid afterwards.
- Offers that a student can no longer accept stay "Pending" until the student declines them, the company revokes them or they expire. The company does not see the reason.
- "Students placed" on the TPO dashboard still counts selected students, whatever the policy says. The offers page shows accepted offers. The analytics page of [feature 8](08-analytics-reports.md) follows the policy.
- A policy starts at once. It cannot be planned for a later date.

## 14. Interview questions

**Why is the policy in the database and not in a configuration file?**
The TPO changes it, not a developer. It also needs checks, a history and a lock together with applications. A file has none of them.

**Why does a student not have a `placed` column?**
It would be a copy of facts that are already in applications and offers, and it could become wrong. After each change of the policy it would also have to be
calculated again for everybody.

**How do you make sure that a student cannot accept too many offers with several requests at once?**
Accepting locks the student's row first. The second request waits until the first one has committed, then counts again and sees the new acceptance.

**Why is a unique index not enough here?**
A unique index can say "at most one". The maximum can be any number and can change. That needs counting, and counting needs a lock.

**Why a shared lock on the policy for applying?**
Without it, the policy could change between the check and the save. An exclusive lock would work too, but then all students would apply one after the other.

**You use both a lock and a version number for the policy. Why?**
They solve different problems. The lock protects some milliseconds of one transaction. The version protects the minutes in which a person looks at the page.

**What prevents deadlocks?**
One fixed order for all locks. The policy is always the first. If everybody locks in the same order, nobody can wait in a circle.

**Why does the new policy not cancel existing applications?**
Students and companies acted by the rules of that time. A rule for the past would also be hard to explain and impossible to undo.
