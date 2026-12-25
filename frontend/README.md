# Campus Placement Management System: frontend

React 19, Vite, Tailwind CSS 4, React Router 7 and Axios. Requires Node.js 20.19 or later.

## Run locally

1. Start the backend on port 8080 (from `backend/`): `./mvnw spring-boot:run`
2. From `frontend/`:

```bash
npm install
npm run dev      # http://localhost:5173
npm run lint
npm run build    # output in dist/
```

Vite forwards `/api` requests to `http://localhost:8080`, so the backend needs no CORS configuration
in development. To use another backend address, set `BACKEND_URL` when starting Vite.

In production, serve `dist/` and the API from the same origin (for example behind Nginx), and send
unknown paths to `index.html`.

## Structure

| Folder | Purpose |
| --- | --- |
| `src/api` | Axios instance and one module per backend resource |
| `src/context` | `AuthProvider`: login, logout, current user, session check on startup |
| `src/hooks` | `useAuth`, `useFetch` (loading data), `useForm` (validation and submit state) |
| `src/routes` | Route table and guards |
| `src/layouts` | Dashboard shell with role-based sidebar, and the login/register layout |
| `src/components` | Shared UI |
| `src/pages` | One folder per role |
| `src/utils` | Session storage, validation rules, error messages, roles |

## Pages and APIs

| Page | Access | API |
| --- | --- | --- |
| `/` | Public | None |
| `/login` | Public | `POST /api/auth/login` |
| `/register` | Public | `POST /api/auth/register` (always creates a STUDENT) |
| `/forgot-password` | Public | `POST /api/auth/forgot-password` |
| `/reset-password?token=...` | Public | `POST /api/auth/reset-password` |
| `/student/dashboard` | STUDENT | `GET /api/students/me`, `GET /api/jobs`, `GET /api/students/me/dashboard` |
| `/student/profile` | STUDENT | `GET`, `POST`, `PUT /api/students/me` |
| `/student/jobs`, `/student/jobs/:id` | STUDENT | `GET /api/jobs`, `GET /api/jobs/{id}`, `POST /api/jobs/{id}/apply` |
| `/student/drives`, `/student/drives/:id` | STUDENT | `GET /api/drives`, `GET /api/drives/{id}` |
| `/student/applications`, `/student/applications/:id` | STUDENT | `GET /api/students/me/applications`, `GET .../{id}`, `PATCH .../{id}/withdraw` |
| `/student/interviews` | STUDENT | `GET /api/students/me/interviews` |
| `/company/dashboard` | COMPANY | `GET /api/companies/me`, `GET /api/company/dashboard` |
| `/company/profile` | COMPANY | `GET`, `PUT /api/companies/me` |
| `/company/jobs` | COMPANY | `GET /api/company/jobs` |
| `/company/slots` | COMPANY | `GET /api/company/slots/available` |
| `/company/slots/:id/book` | COMPANY | `GET /api/company/slots/available`, `POST /api/company/booking-requests` |
| `/company/booking-requests`, `/company/booking-requests/:id` | COMPANY | `GET /api/company/booking-requests`, `GET .../{id}`, `PATCH .../{id}/cancel` |
| `/company/drives`, `/company/drives/:id` | COMPANY | `GET /api/company/drives`, `GET /api/company/drives/{id}` |
| `/company/jobs/new` | COMPANY | `POST /api/company/jobs`, `GET /api/company/drives` |
| `/company/jobs/:id` | COMPANY | `GET /api/company/jobs/{id}`, `PATCH .../publish`, `PATCH .../close` |
| `/company/jobs/:id/edit` | COMPANY | `GET`, `PUT /api/company/jobs/{id}`, `GET /api/company/drives` |
| `/company/jobs/:id/applicants` | COMPANY | `GET /api/company/jobs/{id}/applications` |
| `/company/applications`, `/company/applications/:id` | COMPANY | `GET /api/company/applications`, `GET .../{id}`, `PATCH .../{id}/shortlist`, `/select`, `/reject` |
| `/company/applications/:id/interviews/new` | COMPANY | `POST /api/company/applications/{id}/interviews` |
| `/company/interviews` | COMPANY | `GET /api/company/interviews`, `PATCH .../{id}/complete`, `/cancel` |
| `/company/interviews/:id/edit` | COMPANY | `GET`, `PUT /api/company/interviews/{id}` |
| `/tpo/dashboard` | TPO | `GET /api/tpo/dashboard` |
| `/tpo/applications`, `/tpo/applications/:id` | TPO | `GET /api/tpo/applications`, `GET .../{id}` |
| `/tpo/interviews` | TPO | `GET /api/tpo/interviews` |
| `/tpo/students` | TPO | `GET /api/students` |
| `/tpo/students/:id` | TPO | `GET /api/tpo/students/{id}`, `PATCH .../verify`, `PATCH .../reject` |
| `/tpo/companies`, `/tpo/companies/:id` | TPO | `GET /api/tpo/companies`, `GET /api/tpo/companies/{id}` |
| `/tpo/companies/new` | TPO | `POST /api/tpo/companies` |
| `/tpo/slots`, `/tpo/slots/:id` | TPO | `GET /api/tpo/slots`, `GET .../{id}`, `PATCH .../{id}/block`, `/unblock` |
| `/tpo/slots/new`, `/tpo/slots/:id/edit` | TPO | `POST /api/tpo/slots`, `GET`, `PUT /api/tpo/slots/{id}` |
| `/tpo/booking-requests`, `/tpo/booking-requests/:id` | TPO | `GET /api/tpo/booking-requests`, `GET .../{id}`, `PATCH .../{id}/approve`, `/reject` |
| `/tpo/drives`, `/tpo/drives/:id` | TPO | `GET /api/tpo/drives`, `GET .../{id}`, `PATCH .../{id}/start`, `/complete`, `/cancel` |
| `/tpo/drives/new` | TPO | `POST /api/tpo/drives`, `GET /api/tpo/companies`, `GET /api/tpo/slots` |
| `/tpo/drives/:id/edit` | TPO | `GET`, `PUT /api/tpo/drives/{id}` |
| `/tpo/drives/:id/reschedule` | TPO | `GET /api/tpo/drives/{id}`, `PATCH .../reschedule`, `GET /api/tpo/slots` |
| `/tpo/jobs` | TPO | `GET /api/tpo/jobs` |

`GET /api/auth/me` checks a kept token after a page refresh. `GET /api/users`,
`GET /api/students/me/interviews/{id}` and `GET /api/tpo/interviews/{id}` exist in the backend but no page uses them yet.
The applicant and application pages also load interviews: the company through
`GET /api/company/applications/{id}/interviews`, the student through `GET /api/students/me/interviews`.

## Authentication notes

- The token is held in memory and copied to `sessionStorage` so a refresh does not sign the user out.
  Passwords are never stored.
- **Trade-off:** if an attacker managed to run JavaScript on the page (XSS), they could read the token from
  `sessionStorage`. Three things limit this: React escapes rendered text, the storage is cleared when the tab
  closes, and the token expires after one hour. An `HttpOnly` cookie would be stronger, but needs backend
  changes and CSRF protection. For memory-only tokens, remove the `sessionStorage` calls in
  `src/utils/session.js`; users then sign in again after each refresh.
- Logging out removes the token from the browser, but a copied token would stay valid until it expires.
  Changing the password through a reset link does end every session of that user.
- The reset page moves its token from the address into memory at once, so reloading the page loses it. The link in
  the email still works. A `strict-origin` referrer policy keeps the token out of requests to other pages.
- A 401 ends the session only if the request carried the current token. Wrong login details also return 401,
  and those just show an error on the form.
- Route guards only control what is displayed. The backend enforces access on every request.
