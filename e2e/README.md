# Browser tests

```bash
cd e2e
./run.sh
```

This builds the backend and frontend in a temporary folder, starts a throwaway PostgreSQL server, runs the tests in
a headless browser and removes everything afterwards. It does not use your real database, `backend/.env` or any
server you already have running.

- `accounts.test.mjs`: registration, login, sessions, route guards and the student profile
- `placement.test.mjs`: companies, jobs, eligibility, profile verification, applying, selection, TPO tracking and dashboards
- `drives.test.mjs`: placement drives
- `interviews.test.mjs`: scheduling, joining, feedback privacy and automatic cancellation
- `passwords.test.mjs`: password recovery. `mailbox.mjs` receives the emails, so nothing real is sent
- `scheduling.test.mjs`: the drive calendar, booking requests, conflicts, rescheduling and older drives

They run one file at a time in this order and share one database. The order matters, because some of them check exact
dashboard totals. To run only some of them: `E2E_ONLY="drives scheduling" ./run.sh`

It needs PostgreSQL server tools, Java 21, installed frontend packages (`npm install` in `frontend/`) and a recent Chromium. It uses Playwright's
Chromium from `~/.cache/ms-playwright` if present; otherwise set `CHROME_PATH`.

Options: `E2E_SCREENSHOTS=/some/folder` saves screenshots. `E2E_DB_PORT`, `E2E_API_PORT`, `E2E_WEB_PORT` and `E2E_SMTP_PORT` change the
ports.
