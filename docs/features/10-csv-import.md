# Feature 10: Bulk CSV import

Two imports share one design:

1. The **placement office** creates accounts and academic profiles of many students.
2. A **company** fills in attendance and results of a round.

## 1. The three steps

```
Template  ->  Check the file (preview)  ->  Confirm
              saves nothing                 checks everything again, then saves
```

The server does not keep the file between the steps. The browser sends it again with the **fingerprint** of the preview.

### The fingerprint

It is a SHA-256 hash of the file, of the outcome of every row, and of the versions of the results that would be replaced. When the user confirms, the server
checks the file from the start and calculates the fingerprint again. If anything is different, it answers 409 and saves nothing, and the page shows a new preview.

This covers a changed file, a student who registered in the meantime, and a result that a colleague changed. The fingerprint is **not** a permission. Somebody who
invents one still passes every check.

## 2. Students

| Column | Needed | Rule |
| --- | --- | --- |
| `name`, `email` | Yes | As for registration |
| `roll_number` | Yes | Must not exist yet |
| `branch` | Yes | A code from the list of branches |
| `graduation_year` | Yes | 2000 to 2100 |
| `cgpa` | Yes | 0 to 10, up to 2 decimals |
| `degree` | No | `BTECH`, `MTECH`, … |
| `tenth_percentage` | No | 0 to 100 |
| `pre_degree_qualification`, `pre_degree_percentage` | No | Both or neither |
| `active_backlogs`, `total_backlogs` | No | Both or neither. Active at most total |
| `phone_number` | No | 10 digits |

The rules are the ones of the student's own form. The import builds the same `StudentRequest` and uses the same checks.

### What happens to a row

| Outcome | Meaning |
| --- | --- |
| Valid | Will be created |
| Duplicate | The email address or roll number already exists, or is in the file twice. If it is twice in the file, **all** copies are refused, because nobody can know which one is right |
| Invalid | Something is wrong. The message names the column |

**The import only creates.** There is no update, so a verified profile can never be overwritten.

**All valid rows are saved together or none.** Rows with problems are left out. The TPO sees this before confirming, downloads
"Rows with problems", corrects that file and uploads it again.

### First sign-in

1. The account is created **without a password**. The password column holds text that is not a BCrypt hash, so nothing matches it. It is different for every account.
2. The student gets an email. It has no password and no secret link.
3. The student opens "Forgot password", enters the address, and receives the usual link. It works once and for 15 minutes.
4. The student chooses a password and signs in.

This proves that the address belongs to the student. The existing reset is reused, and no link that is valid for weeks lies in a mailbox. If the first email is
lost, the student can still use "Forgot password" at any time.

Imported profiles are **waiting for review**, like all others. The TPO still verifies them.

## 3. Round results

| Column | Values |
| --- | --- |
| `roll_number` | From the template |
| `student_name` | From the template. If it does not match the roll number, the row is refused: some columns were probably sorted without the others |
| `attendance` | `PRESENT` or `ABSENT` |
| `result` | `PASSED`, `FAILED` or empty |
| `feedback` | Internal. Students never see it |

- The template has the candidates of this round who are still in the process, with what is already saved.
- `PASSED` with `ABSENT` is refused.
- Empty cells change nothing. They never delete a result or feedback.
- **All or nothing.** One wrong row stops the whole file, as on the results page.
- Confirming calls `RoundService.saveResults`, the same method as the page. So the time of the round, completed interviews, versions, locks and the audit record are the same.
- **Nothing is published.** Students are told only when the company presses "Publish results".

## 4. API

| Method | Address | Purpose |
| --- | --- | --- |
| GET | `/api/tpo/student-imports/template` | Template |
| POST | `/api/tpo/student-imports/preview` | Check. Form field `file` |
| POST | `/api/tpo/student-imports/problems` | Rows with problems as CSV |
| POST | `/api/tpo/student-imports` | Confirm. Form fields `file` and `fingerprint` |
| GET | `/api/company/jobs/{jobId}/rounds/{roundId}/results-import/template` | Template of this round |
| POST | `…/results-import/preview`, `…/problems` and `…/results-import` | The same three steps |

| Status | Meaning |
| --- | --- |
| 400 | Not a CSV file, a missing or unknown column, or too many rows |
| 404 | A round of another company |
| 409 | Something changed after the preview, nothing to save, or the round is not open |
| 413 | Larger than 1 MB |

Limits: 1 MB, and 500 students or 1,000 results in one file.

## 5. Important files

| File | Responsibility |
| --- | --- |
| `service/Csv` | Reads and writes CSV with Commons CSV |
| `service/ImportFiles` | What both imports share: size, fingerprint, report of problems |
| `service/StudentImportService` | Checks and creates students |
| `service/RoundResultImportService` | Turns a file into the request of the results page |
| `UserService.createAccountWithoutPassword` | The account before the first password |
| `components/CsvImport.jsx` | The three steps on both pages |

## 6. Database

No migration. The new audit action `STUDENT_IMPORTED` and the notification `ACCOUNT_CREATED` are text values in existing columns.

## 7. Reading CSV correctly

`line.split(",")` breaks with `"Rao, Anu"`. Commons CSV handles commas, quotes and line breaks inside quotes. In addition:

- The file must be real UTF-8. Otherwise it is refused, instead of silently changing letters in names.
- A misspelled column name is an error. Otherwise the whole column would be lost without a word.
- Row numbers are the ones of the spreadsheet, also after empty lines.
- Numbers like `1e999999999` are refused before they reach `BigDecimal`. They would use all the memory.
- The apostrophe that protects our own files against formulas is removed when reading them again.

## 8. Security and concurrency

- Only a TPO can import students, and only the owner of a job its results.
- Student imports run one after the other (PostgreSQL advisory lock). Two imports with the same students in a different order could otherwise wait for each other for ever.
- Somebody registers with an address of the file at the very same moment: the unique constraint refuses it, the answer is 409, and no row is saved.
- Result imports lock the job, like every change to a round.
- One audit record for each imported student, without marks. One record for each import of results, as when saving on the page.
- One notification for each new student. The placement office is not told about its own import.

## 9. Interview questions

**Why send the file twice instead of storing it?** Stored files need a table, an owner, an expiry and a cleanup. Sending 1 MB again is simpler, and the second check is needed anyway.

**Why check again if the preview was fine?** Minutes can pass, and a client can send anything. A check in the browser or in an earlier request is never a guarantee.

**Why not send a password by email?** Email is not encrypted from end to end and stays in the mailbox. A random password also has to be shown to somebody, or sent.

**Why no Spring Batch?** 500 rows take a moment in one transaction. Spring Batch is for jobs of millions of rows that must continue after a crash, and it needs its own tables.

**Why are valid students saved without the invalid ones, but results only all together?** Students do not depend on each other, and what is left out is listed. A round with half of its results is confusing, and the page already works this way.

**How do you avoid N+1 queries while checking?** All addresses and all roll numbers are looked up with one query each.

## 10. Known limitations

- Existing profiles cannot be updated by a file.
- Every email is sent through the normal mail account. A free Gmail account allows about 500 a day and a free Brevo account 300, and emails that wait longer than 48 hours are given up. "Forgot password" still works for these students.
- Password resets are limited to 20 per 15 minutes for one network address. A whole campus can share one address. Raise `PASSWORD_RESET_MAX_PER_IP` before a large import.
- A company cannot reset a result to "Not recorded" by a file.
- Commas only. A spreadsheet that saves with semicolons is refused with a message.
