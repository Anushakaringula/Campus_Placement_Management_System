# Campus Placement Management System

[![CI](https://github.com/Anushakaringula/Campus_Placement_Management_System/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Anushakaringula/Campus_Placement_Management_System/actions/workflows/ci.yml)

A full-stack web application that runs campus recruitment from the verified student profile to the accepted offer, with separate workspaces for students, companies and the Training and Placement Office (TPO).

**Live demo: [campus-placement-bice.vercel.app](https://campus-placement-bice.vercel.app)**
([API health check](https://placement-backend-jevz.onrender.com/api/health))

> The backend runs on a free plan and sleeps after 15 minutes without visitors, so the first request can take a minute or two.
> Anyone can register as a student. Company and TPO accounts are issued, not self-registered.

**Contents:** [Overview](#overview) · [Features](#features) · [Screenshots](#screenshots) · [Technology](#technology-stack) · [Architecture](#system-architecture) · [Database](#database-design) · [API](#rest-api) · [Security](#security) · [Deployment](#production-deployment) · [Local setup](#local-development) · [Testing and CI](#testing-and-ci) · [Documentation](#documentation)

## Overview

Placement offices often coordinate recruitment through spreadsheets, forms and email. Eligibility is checked by hand, campus visits clash, students cannot see where they stand, and placement figures have to be compiled separately.

This system keeps the whole process in one place:

1. A student submits an academic profile, and the TPO verifies it.
2. A company requests a campus slot. The TPO's approval creates the placement drive.
3. The company publishes jobs with eligibility rules. The backend checks every rule when a student applies.
4. The company shortlists applicants, runs recruitment rounds and interviews, and makes selections.
5. Selected students accept or decline offers, and the TPO's placement policy decides what they may still apply for.

## Features

### Student

- Registration confirmed by email, and password reset by email
- Academic profile with TPO verification, and self-declared skills
- Job listing that shows each eligibility rule, the student's own value and whether it is met
- Versioned PDF resumes; each application keeps the exact version submitted
- Application tracking with round schedules, published results and interviews
- Accepting or declining offers before their deadline

### Company

- Slot requests for campus visits, and an overview of the company's own drives
- Job postings with rules for branch, graduation year, CGPA, percentages, backlogs and skills
- Applicant review with resume preview, bulk shortlisting and bulk selection
- Recruitment rounds with attendance and results, including CSV import of results
- Interview scheduling (online or offline) with feedback that only the company sees
- Releasing and revoking offers, plus analytics and CSV reports for its own jobs

### TPO

- Student profile verification, and bulk student import from CSV
- Company account creation
- Drive calendar with slots, booking approvals, rescheduling and conflict prevention
- Configurable placement policy: when a student counts as placed, dream-job rules, offer limits and participating batches
- Read-only monitoring of applications, rounds, interviews and offers
- Placement analytics, CSV reports and a searchable audit log

Every role also has a dashboard, a calendar of its own dates, and a notification center. Important events are sent by email too.

## Screenshots

The people and companies shown are invented test data.

| TPO dashboard | TPO analytics |
| --- | --- |
| ![TPO dashboard with pending reviews and recruitment totals](docs/ui-review/after/tpo-dashboard.png) | ![Analytics with recruitment funnel and placement rate by branch](docs/ui-review/after/tpo-analytics.png) |

| Student dashboard | Company dashboard |
| --- | --- |
| ![Student dashboard with applications and profile status](docs/ui-review/after/student-dashboard.png) | ![Company dashboard with jobs, applicants and interviews](docs/ui-review/after/company-dashboard.png) |

More pages, including mobile views: [docs/ui-review](docs/ui-review/README.md)

## Technology stack

| Layer | Technologies |
| --- | --- |
| Frontend | React 19, Vite 8, Tailwind CSS 4, React Router 7, Axios, Chart.js |
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Data JPA (Hibernate), Bean Validation |
| Database | PostgreSQL, Flyway migrations |
| Files and email | Supabase Storage or a local folder; Brevo HTTP API or SMTP |
| Testing | JUnit 5, Spring Boot Test, Node.js test runner with a headless Chromium browser |
| Delivery | Docker, GitHub Actions, Vercel, Render, Neon |

## System architecture

The React application calls a stateless REST API. Business rules live in the service layer, and PostgreSQL constraints act as the final guard.

```mermaid
flowchart TB
    UI["React single-page application<br/>Student, Company and TPO workspaces"]

    subgraph API["Spring Boot backend"]
        SEC["Spring Security<br/>JWT validation and role rules"]
        CTRL["REST controllers"]
        SVC["Services<br/>eligibility, scheduling, rounds, offers, policy"]
        REPO["Spring Data JPA repositories"]
        JOBS["Background workers<br/>email delivery, offer expiry, file cleanup"]
        FS["File storage interface"]
        MAIL["Mailer"]
        SEC --> CTRL --> SVC --> REPO
        SVC --> FS
        SVC --> MAIL
        JOBS --> REPO
        JOBS --> MAIL
        JOBS --> FS
    end

    DB[("PostgreSQL")]
    FILES[("Private resume storage")]
    EMAIL["Email provider"]

    UI -->|"JSON over HTTP, Bearer token"| SEC
    REPO --> DB
    FS --> FILES
    MAIL --> EMAIL
```

Design decisions worth a look:

- **One place for each rule.** `EligibilityService` alone decides who may apply, both when jobs are listed and when an application is submitted.
- **Safe concurrent changes.** Transactions take row locks in one documented order, which prevents circular waits. See [Applications](backend/README.md#applications).
- **No double bookings.** PostgreSQL exclusion constraints reject overlapping slots and active drives, even if two requests arrive together.
- **Reliable notification emails.** An email is saved in the same transaction as its event and sent afterwards, with retries. A mail failure never undoes the operation.

## Database design

The schema has 27 application tables. Flyway creates it, and Hibernate only validates it (`ddl-auto=validate`). The diagram shows the main entities; tables for skills, eligibility rules, notifications, tokens, policy and audit records are left out.

```mermaid
erDiagram
    USERS ||--o| STUDENTS : "has profile"
    USERS ||--o| COMPANIES : represents
    BRANCHES |o--o{ STUDENTS : groups
    STUDENTS ||--o{ RESUMES : uploads
    STUDENTS ||--o{ APPLICATIONS : submits
    RESUMES |o--o{ APPLICATIONS : "attached to"
    COMPANIES ||--o{ JOBS : posts
    COMPANIES ||--o{ DRIVE_BOOKING_REQUESTS : sends
    COMPANIES ||--o{ PLACEMENT_DRIVES : holds
    DRIVE_SLOTS ||--o{ DRIVE_BOOKING_REQUESTS : "requested in"
    DRIVE_SLOTS |o--o{ PLACEMENT_DRIVES : schedules
    DRIVE_BOOKING_REQUESTS |o--o| PLACEMENT_DRIVES : "approved as"
    PLACEMENT_DRIVES |o--o{ JOBS : includes
    JOBS ||--o{ APPLICATIONS : receives
    JOBS ||--o{ RECRUITMENT_ROUNDS : "is assessed in"
    RECRUITMENT_ROUNDS ||--o{ ROUND_RESULTS : records
    APPLICATIONS ||--o{ ROUND_RESULTS : earns
    APPLICATIONS ||--o{ INTERVIEWS : schedules
    APPLICATIONS ||--o{ OFFERS : "leads to"
```

Rules enforced by the database itself include:

- One application per student and job
- At most one released or accepted offer per application
- At most one active booking request per slot, and one open round per job
- An append-only audit log, protected by a trigger against updates and deletes

Migrations: [backend/src/main/resources/db/migration](backend/src/main/resources/db/migration)

## REST API

A selection of the main endpoints. The [frontend README](frontend/README.md#pages-and-apis) maps every page to the endpoints it uses.

| Method and path | Access | Purpose |
| --- | --- | --- |
| `POST /api/auth/register`, `/register/confirm` | Public | Request a student account, then confirm it by email |
| `POST /api/auth/login` | Public | Return a JWT |
| `POST /api/auth/forgot-password`, `/reset-password` | Public | Reset a password by email |
| `GET`, `POST`, `PUT /api/students/me` | Student | Read, create or update the own profile |
| `GET`, `POST /api/students/me/resumes` | Student | List or upload resumes |
| `GET /api/jobs` | Student | Open jobs with the eligibility result |
| `POST /api/jobs/{jobId}/apply` | Student | Apply for a job |
| `PATCH /api/students/me/offers/{id}/accept`, `/decline` | Student | Answer an offer |
| `POST /api/company/booking-requests` | Company | Request a campus slot |
| `POST /api/company/jobs`, `PATCH .../{id}/publish` | Company | Create and publish a job |
| `PATCH /api/company/jobs/{jobId}/applications/shortlist`, `/select` | Company | Shortlist or select in bulk |
| `POST /api/company/jobs/{jobId}/rounds` | Company | Add a recruitment round |
| `POST /api/company/applications/{applicationId}/interviews`, `/offers` | Company | Schedule an interview or release an offer |
| `PATCH /api/tpo/students/{id}/verify`, `/reject` | TPO | Review a student profile |
| `PATCH /api/tpo/booking-requests/{id}/approve`, `/reject` | TPO | Decide on a slot request |
| `GET`, `PUT /api/tpo/placement-policy` | TPO | Read or change the placement policy |
| `GET /api/tpo/analytics`, `/api/tpo/reports/{report}` | TPO | Statistics and CSV reports |
| `GET /api/tpo/audit-logs` | TPO | Search the audit log |
| `GET /api/notifications` | All roles | Own notifications |

## Security

**Authentication**

- Passwords are hashed with BCrypt. Login returns an HS256-signed JWT that is valid for one hour.
- Each token is tied to the current password, so a password reset ends all of that user's sessions.
- Registration and reset links work once and expire after 24 hours and 15 minutes. The database stores only hashes of their tokens.
- Registration and password-reset requests get the same answer whether or not an account exists.

**Authorization**

- Every endpoint is listed with its role in [SecurityConfig](backend/src/main/java/com/iiitbasar/placement/config/SecurityConfig.java). Anything not listed is denied.
- Services also check ownership, so a company reaches only its own jobs and applicants, and a student only their own records.

**Protection of data and requests**

- Login, registration and password-reset attempts are rate limited.
- Resumes must be PDFs of at most 5 MB. They are stored privately and served only through authorized API requests.
- CORS accepts only configured origins. The website sends a Content Security Policy and headers against framing and content sniffing.
- The audit log records changes with their old and new values, without passwords, tokens or interview feedback.

**Known trade-offs:** the browser keeps the token in `sessionStorage`, and rate limits are held in memory, so they apply to a single backend instance. The reasoning is in the [frontend](frontend/README.md#authentication-notes) and [backend](backend/README.md#password-reset-by-email) documentation.

## Production deployment

```mermaid
flowchart LR
    USER["Browser"]
    VERCEL["Vercel<br/>React static build"]
    RENDER["Render<br/>Docker container, Spring Boot"]
    NEON[("Neon<br/>PostgreSQL")]
    SUPA[("Supabase Storage<br/>private bucket")]
    BREVO["Brevo<br/>email API"]

    USER -->|"loads website"| VERCEL
    USER -->|"HTTPS API calls"| RENDER
    RENDER -->|"TLS"| NEON
    RENDER --> SUPA
    RENDER --> BREVO
```

- Vercel deploys the website from `main`. The backend is defined in [render.yaml](render.yaml) and released manually.
- The backend runs pending Flyway migrations before it accepts requests.
- Secrets exist only in the settings of the hosting services, never in the repository or the image.
- An [encrypted backup workflow](docs/BACKUP.md) is included and can be switched on for each repository.

Step-by-step guide: [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md)

## Local development

**Requirements:** Java 21, Node.js 20.19 or later, PostgreSQL 14 or later, and a Bash shell.

**1. Create the database**

```bash
git clone https://github.com/Anushakaringula/Campus_Placement_Management_System.git
cd Campus_Placement_Management_System

sudo -u postgres createuser --pwprompt placement_user
sudo -u postgres createdb --owner=placement_user campus_placement
```

**2. Configure and start the backend**

```bash
cd backend
cp .env.example .env                # then fill in your own values
bash scripts/db.sh local migrate    # creates the tables
bash ./mvnw spring-boot:run         # http://localhost:8080
```

**3. Start the frontend** in a second terminal, from the project root

```bash
cd frontend
npm install
npm run dev                         # http://localhost:5173
```

Vite forwards `/api` to port 8080, so the frontend needs no configuration locally.

### Environment variables

Set these in `backend/.env`, which Git ignores.

| Variable | Needed locally | Purpose |
| --- | --- | --- |
| `DB_PASSWORD` | Yes | Password of the database user |
| `JWT_SECRET` | Yes | Base64 of at least 32 random bytes, for example from `openssl rand -base64 48` |
| `DB_URL`, `DB_USERNAME` | If different | Default to `campus_placement` on localhost and `placement_user` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | For email | SMTP settings. Student registration and password reset need working email |
| `FIRST_TPO_NAME`, `FIRST_TPO_EMAIL`, `FIRST_TPO_PASSWORD` | First start | Create the first TPO account. Remove them afterwards |
| `STORAGE_TYPE` | No | `local` by default, or `supabase` |

Production needs further variables, including `CORS_ALLOWED_ORIGINS`, `FRONTEND_BASE_URL`, `BREVO_API_KEY` and the Supabase settings. The frontend build needs `VITE_API_BASE_URL`. The [deployment guide](docs/DEPLOYMENT.md#environment-variables-of-the-backend) explains all of them.

## Testing and CI

| Suite | Command, from the project root | Scope |
| --- | --- | --- |
| Backend | `bash backend/scripts/test-isolated.sh` | More than 450 JUnit test methods, run against a real PostgreSQL server |
| Migrations | `bash backend/scripts/test-migrations.sh` | New and existing databases, backup and restore |
| Browser | `bash e2e/run.sh` | About 170 end-to-end tests across all three roles |
| Frontend | `npm run lint` and `npm run build`, in `frontend/` | Static checks and production build |

The backend and browser suites start a temporary PostgreSQL server and never touch the development database. They need the PostgreSQL server tools; the browser suite has [further requirements](e2e/README.md).

[GitHub Actions](.github/workflows/ci.yml) runs on every pull request and on pushes to `main` and `dev`:

```mermaid
flowchart LR
    B["Backend<br/>migrations and tests"] --> E["Browser<br/>end-to-end tests"]
    F["Frontend<br/>lint, build, npm audit"] --> E
    I["Docker image<br/>build and health check with 512 MB"]
```

Dependabot proposes monthly dependency updates.

## Documentation

| Document | Content |
| --- | --- |
| [Backend guide](backend/README.md) | Business rules, status transitions, locking, configuration |
| [Frontend guide](frontend/README.md) | Structure, pages and their APIs, design rules |
| [Browser tests](e2e/README.md) | Test files, requirements and options |
| [Deployment](docs/DEPLOYMENT.md) | Hosting setup, environment variables, release process |
| [Backup and restore](docs/BACKUP.md) | Encrypted backups and recovery |

Feature design notes: [eligibility](docs/features/01-advanced-eligibility.md) · [audit log](docs/features/02-audit-logging.md) · [notifications](docs/features/03-notification-center.md) · [resumes](docs/features/04-resume-management.md) · [recruitment rounds](docs/features/05-recruitment-rounds.md) · [offers](docs/features/06-offer-management.md) · [placement policies](docs/features/07-placement-policies.md) · [analytics](docs/features/08-analytics-reports.md) · [calendar](docs/features/09-unified-calendar.md) · [CSV import](docs/features/10-csv-import.md)
