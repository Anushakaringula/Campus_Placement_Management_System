# Feature 1: Advanced eligibility

Companies can set detailed rules for each job. Students see how they compare with every rule. The TPO verifies the new
academic details in the existing review.

## 1. What it does

| Who | Can now |
| --- | --- |
| Student | Add degree, 10th percentage, one of 12th / PUC / Diploma with its percentage, active and total backlogs, and skills |
| Student | See each rule of a job with the required value, their own value and whether it is met |
| Company | Set branches, graduation years, minimum percentages, minimum CGPA, maximum backlogs and required skills. All are optional |
| Company | See the new details and the self-declared skills of its applicants |
| TPO | Review the new details with the existing Verify and Return buttons |

## 2. Database (migration 004)

```mermaid
erDiagram
    branches ||--o{ students : "branch_code (optional)"
    students ||--o{ student_skills : declares
    jobs ||--o{ job_eligible_branches : accepts
    branches ||--o{ job_eligible_branches : "listed in"
    jobs ||--o{ job_graduation_years : accepts
    jobs ||--o{ job_required_skills : needs
```

| Change | Why |
| --- | --- |
| New table `branches` (code, name) | One spelling for each branch. A new branch is one `INSERT`, not a new release |
| `students.branch_code`, nullable | Links to `branches`. The old text in `students.branch` is not changed |
| Six nullable columns on `students` | NULL means "not provided", which is different from 0 |
| `student_skills`, `job_required_skills` | One row per skill, so there are no comma-separated lists |
| `job_eligible_branches`, `job_graduation_years` | A job can accept several values. No rows means "no rule" |
| Four nullable columns on `jobs` | NULL means "no rule" |

**Existing data**

- Only spellings that are certain get a branch code, such as `cse`, `Mechanical` or `Computer Science & Engineering`.
  Other texts stay as they are with an empty `branch_code`.
- The single `jobs.graduation_year` is copied to `job_graduation_years`. The old column stays, but nothing uses it now.
- Nobody's verification status changes.

**Rules the database enforces itself:** percentages from 0 to 100, active backlogs never more than total backlogs, a
qualification always together with its percentage, and no skill twice in different capital letters.

### Running it

From `backend/`, with the backend stopped:

```bash
# 1. Backup
pg_dump -h localhost -U placement_user campus_placement > ~/campus_placement_backup.sql

# 2. Optional: see your current branch texts. This only reads.
psql -h localhost -U placement_user -d campus_placement -c "SELECT branch, count(*) FROM students GROUP BY branch ORDER BY branch"

# 3. Migrate
psql -h localhost -U placement_user -d campus_placement -v ON_ERROR_STOP=1 -f db/migrations/004_advanced_eligibility.sql

# 4. Check. Rows with an empty branch_code were not recognised.
psql -h localhost -U placement_user -d campus_placement -c "SELECT branch, branch_code, count(*) FROM students GROUP BY 1, 2 ORDER BY 2 NULLS FIRST"
```

The commands to undo it are at the end of the script. Undoing deletes the new details, skills and job rules.

If the new backend starts before the migration, it stops with a message such as `missing table [branches]`. That is
`ddl-auto=validate` doing its job.

## 3. API

| Method and path | Role | Change |
| --- | --- | --- |
| `GET /api/branches` | Any logged-in user | New. Standard branches for the forms |
| `PUT /api/students/me/skills` | STUDENT | New. Replaces the student's own skill list |
| `POST`, `PUT /api/students/me` | STUDENT | Six optional fields. `branch` must be a standard code |
| `PATCH /api/tpo/students/{id}/verify` | TPO | The body also repeats the new details |
| `POST /api/company/jobs`, `PUT /api/company/jobs/{id}` | COMPANY | New rule fields. `graduationYears` replaces `graduationYear` |
| `GET /api/jobs`, `GET /api/jobs/{id}` | STUDENT | `eligibility.criteria` is new |
| `POST /api/jobs/{id}/apply` | STUDENT | Checks all the new rules. 422 if one fails |

One line of the breakdown:

```json
{
  "rule": "TENTH_PERCENTAGE",
  "label": "10th percentage",
  "required": "At least 80.00%",
  "actual": null,
  "passed": false
}
```

`actual` is `null` when the student has not provided the value.

## 4. How it works

### Checking eligibility

`EligibilityService.check()` was already the only place that decides. It now adds one line per rule:

1. Is the job open? If not, note the reason.
2. Has a company already selected the student? If so, add a failed "Campus selection" line. (Since Feature 7, the
   [placement policy](07-placement-policies.md) decides this.)
3. Is the profile verified?
4. For each rule **that the company set**, compare the values. A missing value fails that rule only.
5. The student is eligible when no reason was collected.

**Example.** The job needs 80% in 10th class and accepts CSE and ECE. The student is in ECE and has no 10th percentage.

| Rule | Required | Actual | Result |
| --- | --- | --- | --- |
| Verification | Verified | Verified | Met |
| Branch | CSE, ECE | ECE | Met |
| 10th percentage | At least 80% | Not provided | Not met |

For a job without a 10th percentage rule, the same student is eligible.

### Reverification

```mermaid
stateDiagram-v2
    [*] --> PENDING: create profile
    PENDING --> VERIFIED: TPO verifies
    PENDING --> REJECTED: TPO returns
    VERIFIED --> REJECTED: TPO returns
    REJECTED --> PENDING: student saves
    VERIFIED --> PENDING: student adds a missing detail
```

`StudentService.updateProfile()` compares the saved details with the request, using the record `AcademicDetails`:

| A VERIFIED student | Result |
| --- | --- |
| Changes or removes a saved detail | 409, details are locked |
| Adds a missing detail | Saved, and the profile becomes PENDING |
| Changes only the phone number | Saved, stays VERIFIED |
| Changes skills (separate request) | Saved, stays VERIFIED |

The form shows a warning before saving, and the button changes to "Save and send for review".

### Selection is not an offer

Tests confirm that a student with a SELECTED application cannot apply again, while a SHORTLISTED student can. This is
about **selection** only. Offers do not exist yet. The placement policy feature will decide whether selection, an
accepted offer or both should block a student.

## 5. Concepts used

| Concept | Where | In simple words |
| --- | --- | --- |
| Java record | `AcademicDetails` | Gets `equals()` for all fields, so comparing two profiles is one call |
| BigDecimal scale | `AcademicDetails` | `equals()` says 8.5 and 8.50 differ. Trailing zeros are removed first |
| `@ElementCollection` | `Student.skills` | A list of plain values in its own table, without its own entity |
| `@ManyToMany` | `Job.eligibleBranches` | A join table between two entities |
| `@BatchSize` | Both | Loads the collections of up to 50 rows with one query, which avoids N+1 queries |
| Container element validation | `List<@NotBlank String>` | Checks each item of a list |
| CHECK constraint, `num_nulls` | Migration 004 | The database refuses half-filled pairs |
| Unique index on an expression | `lower(skill)` | "Java" and "java" count as the same |
| Controlled component | `CheckboxGroup`, `SkillsInput` | React state holds the value, and the input only shows it |

## 6. Security and concurrency

- The profile owner always comes from the token. No request contains a student ID.
- The browser's eligibility result is never trusted. `apply()` checks everything again.
- Applying holds a shared lock on the student row. Profile and skill edits need an exclusive lock on it. So a student
  cannot apply halfway through an edit, and tests prove both cases.
- The TPO's verify request repeats all details that were on screen. If the student changed one meanwhile, it returns 409.
- Skills are shown as "Declared by the student" to companies and the TPO.

## 7. Tests

| Where | What |
| --- | --- |
| `EligibilityServiceTest` | Every rule exactly at its limit, just beyond it, missing and not set |
| `AdvancedEligibilityApiTest` | Validation, reverification, locked details, older branches, skills, job rules, roles and query counts |
| `ApplicationConcurrencyTest` | Applying during a profile edit and during a skill edit |
| `e2e/eligibility.test.mjs` | The whole flow in a browser, and phone layout |

```bash
cd backend && ./scripts/test-isolated.sh
cd ../e2e && ./run.sh          # after the first one has finished
```

## 8. Try it by hand

1. Run the migration, then start the backend and frontend.
2. As a **company**, create a job with branches CSE and ECE, a minimum 10th percentage of 80 and the skill Java. Publish it.
3. As a **verified student** without the new details, open the job. It lists what is missing.
4. Open "My profile". Add the skill Java. The profile stays Verified.
5. Choose "Edit profile" and add the 10th percentage. Read the warning, then save. The profile is now Pending review.
6. Open any job. Applying is blocked.
7. As the **TPO**, open the student and verify the new details.
8. As the **student**, open the job again. Every rule is met, so apply.
9. As the **company**, open the applicant and look at the new details and skills.

## 9. Known limitations

- Skill names must match apart from capitals and spaces. "ReactJS" and "React" are different skills.
- One percentage limit covers 12th, PUC and Diploma. A company cannot set different limits for them.
- Marks are percentages. A student whose certificate shows a grade point must convert it, and the TPO checks it.
- Degree is stored and verified, but it is not a job rule yet.
- Rules can change only while a job is a draft, as before.
- New branches are added with SQL. There is no screen for them.
- The TPO sees the current details, not which ones are new since the last review.

## 10. Interview questions

1. **Why check eligibility again when the student applies?**
   The page may be old, and anyone can send a request without the page. Only the server's check counts.
2. **Why is a missing value NULL and not 0?**
   0 backlogs is good news, and an unknown number is not. Mixing them would make students wrongly eligible.
3. **Why a `branches` table instead of a Java enum?**
   Branches are data that a university changes. An enum would need a new release for each one.
4. **Why keep the old branch text?**
   The migration cannot be sure about every spelling. Guessing would silently change verified data.
5. **What is the N+1 problem, and how is it avoided here?**
   One query loads N jobs, then N more load their skills. `@BatchSize` loads them together. A test compares the number of
   queries for one job and for six.
6. **Why do skills have their own endpoint?**
   A skill edit can then never touch verified details, and saving the profile can never erase skills.
7. **What if a student edits the profile while applying?**
   Both need the student row. One waits for the other and then sees the saved result.
8. **Why both Bean Validation and CHECK constraints?**
   Validation gives a friendly message for each field. The constraint also protects against bugs and manual SQL.
9. **How can a verified student add details without losing the meaning of "verified"?**
   Saved values stay locked. A new value sends the whole profile back for review.
10. **Why does `equals()` fail for 8.5 and 8.50?**
    `BigDecimal.equals()` also compares the number of decimals. Use `compareTo()` or remove trailing zeros.
