# Browser tests

```bash
cd e2e
./run.sh
```

This builds the backend and frontend in a temporary folder, starts a throwaway PostgreSQL server, runs the tests in
a headless browser and removes everything afterwards. It does not use your real database, `backend/.env` or any
server you already have running.

- `accounts.test.mjs`: registration by email, login, sessions, route guards and the student profile
- `placement.test.mjs`: companies, jobs, eligibility, profile verification, applying, selection, TPO tracking and dashboards
- `drives.test.mjs`: placement drives
- `interviews.test.mjs`: scheduling, overlapping times, joining, feedback privacy, automatic cancellation and rejecting with a reason
- `passwords.test.mjs`: password recovery. `mailbox.mjs` receives all emails, so nothing real is sent
- `scheduling.test.mjs`: the drive calendar, booking requests, conflicts, rescheduling and older drives
- `eligibility.test.mjs`: job rules, the breakdown, adding details to a verified profile, skills and older branch texts
- `audit.test.mjs`: the audit log's search, filters, sorting, pages, details and hidden values
- `notifications.test.mjs`: the bell, the history page, reading, links to records and an email
- `resumes.test.mjs`: uploading, versions, the default, applying, and reading a resume as each role
- `rounds.test.mjs`: planning and running recruitment rounds, bulk shortlisting, results and selection, cancelling and replacing a round, publishing, correcting a result, the student's timeline and the TPO's numbers
- `offers.test.mjs`: releasing, accepting, declining, revoking and expiring offers, the limit by vacancies, a page left open too long, and the TPO's totals and filters
- `policies.test.mjs`: changing the placement policy, contradicting settings, dream jobs, the maximum of accepted offers, verification, batches and old pages. It puts the default policy back at the end
- `analytics.test.mjs`: statistics, filters, a chart's tooltip and downloaded reports of both roles
- `calendar.test.mjs`: the calendar of each role, its views, filters, links and a conflict
- `imports.test.mjs`: importing students, their first password by email, and importing round results

They run one file at a time in this order and share one database. The order matters, because some of them check exact
dashboard totals. To run only some of them: `E2E_ONLY="drives scheduling" ./run.sh`

The website and the API have different addresses, as online, so CORS and the content security policy are tested too.

It needs PostgreSQL server tools, Java 21, installed frontend packages (`npm install` in `frontend/`) and a recent Chromium. `npm install` warns below Node.js 22, but the tests also pass with 20. It uses Playwright's
Chromium from `~/.cache/ms-playwright` if present; otherwise set `CHROME_PATH`.

Options: `E2E_SCREENSHOTS=/some/folder` saves screenshots. `E2E_DB_PORT`, `E2E_API_PORT`, `E2E_WEB_PORT` and `E2E_SMTP_PORT` change the
ports.
