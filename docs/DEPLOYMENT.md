# Putting the application online

| Part | Service (free plan) | Region |
| --- | --- | --- |
| Website | Vercel | everywhere |
| Backend | Render, as a Docker container | Singapore |
| Database | Neon | Singapore |
| Resumes | Supabase Storage, a private bucket | Singapore |
| Emails | Brevo, over HTTPS | – |

The browser loads the website from Vercel and calls the backend on Render directly. Only the backend knows the database, the bucket and
the email service. No own domain is needed.

**Never** paste a password or key into a file that Git tracks, a chat or a screenshot. They belong into `backend/.env`, `backend/.env.neon`
and the settings of the services.

## 1. Your local database, once

The backend now needs one more table, for registrations that are not confirmed yet. Flyway creates it. Your data stays.

```bash
cd backend
pg_dump -h localhost -U placement_user -Fc -f ~/placement-before-flyway.dump campus_placement
bash scripts/db.sh local check       # changes nothing, must say "identical to the migrations up to V1"
bash scripts/db.sh local baseline    # adds only Flyway's own table and marks V1 as done
bash scripts/db.sh local migrate     # everything newer, such as the table pending_registrations
bash scripts/db.sh local check       # must say "identical to the migrations up to V7"
```

`baseline` compares the whole schema first and refuses a database that differs. `baseline` and `migrate` ask for the database's name.
Locally Flyway does not run when the backend starts (`FLYWAY_ENABLED` is `false`), so you always decide yourself.

## 2. Neon

1. In Neon press **Connect**, switch **Connection pooling off** and look at the address. The host must not contain `-pooler`.
2. Create the file and fill it in with an editor:

   ```bash
   cd backend
   cp .env.neon.example .env.neon
   chmod 600 .env.neon
   ```

   `DB_URL` is `jdbc:postgresql://HOST/DATABASE?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory`,
   without the user and the password.
3. Test and create the tables:

   ```bash
   bash scripts/db.sh neon check     # changes nothing. Must show an encrypted connection and "empty"
   bash scripts/db.sh neon migrate   # V1 to V7: all tables, 9 branches and the default placement policy
   bash scripts/db.sh neon check     # must say that the migrations are valid
   ```

4. In the settings of the compute, set the maximum size to 0.25 CU. The free hours then last about 400 hours a month.

No student, account or test data of your computer is copied.

## 3. Supabase, only for the files

1. Create a project in **Southeast Asia (Singapore)**. Use it for nothing else, because its key opens the whole project.
2. **Storage > New bucket**: name `resumes`, **Public off**, file size limit 5 MB, allowed type `application/pdf`.
3. Copy the project address (`https://….supabase.co`) and, from **Settings > API Keys**, a **secret** key (`sb_secret_…`).

The backend refuses to start if the bucket is public. Its tables are not used, so do not create any.

## 4. Brevo

1. Create an account, and under **Senders** add and confirm the address that the emails come from.
2. Under **SMTP & API > API keys** create a key.
3. Under **Security > Authorised IPs** switch the blocking of unknown addresses **off for API keys**. Render's address changes.
   Brevo may switch it on by itself later, and then every email fails with status 401.

Without an own domain Brevo may replace the sender with an address at `brevosend.com`, and emails may land in the spam folder.
The free plan sends 300 emails a day. The backend stops notification emails at 200, so 100 stay for registrations and passwords.

Brevo replaces the address of every button with one of its own, to count clicks. Only its Enterprise plan can switch that off. The emails for
registration and password reset therefore have no button: their address is plain text, which Brevo leaves alone, so it never sees the token.

A network that allows the internet only through a proxy, such as the one on the campus, blocks Brevo, Supabase and SMTP for the backend. Keep
`STORAGE_TYPE=local` in `backend/.env` there, and expect no emails. Render needs no proxy.

To try it on your computer first, add `MAIL_PROVIDER=brevo`, `BREVO_API_KEY` and `MAIL_FROM` to `backend/.env`, and use "Forgot password".

## 5. Render

1. The code must be on GitHub in the branch `main`.
2. **New > Blueprint**, choose the repository. Render reads `render.yaml` and asks for the values below. The website's address is not known
   yet, so enter `https://placeholder.invalid` for `FRONTEND_BASE_URL` and `CORS_ALLOWED_ORIGINS`.
3. Under **Environment** add, for the first start only, `FIRST_TPO_NAME`, `FIRST_TPO_EMAIL` and `FIRST_TPO_PASSWORD` (12 characters or more).
   For a demonstration, also `DEMO_PASSWORD`.
4. Deploy, and wait until `https://YOUR-SERVICE.onrender.com/api/health` answers `{"status":"UP"}`.
5. The log says "The first placement office account was created". **Delete the three `FIRST_TPO_` variables**, and `DEMO_PASSWORD` too.

## 6. Vercel

1. **Add New > Project**, choose the repository and set **Root Directory** to `frontend`.
2. Environment variable `VITE_API_BASE_URL` = `https://YOUR-SERVICE.onrender.com`, without a slash at the end. Without it the build stops.
3. Deploy. Then set in Render both `FRONTEND_BASE_URL` and `CORS_ALLOWED_ORIGINS` to `https://YOUR-PROJECT.vercel.app` and deploy Render again.

Preview addresses of Vercel cannot use the backend, because only the exact address in `CORS_ALLOWED_ORIGINS` may.

## 7. Backups

Follow [BACKUP.md](BACKUP.md) before real students register.

## Environment variables of the backend

`SPRING_PROFILES_ACTIVE=prod` is already part of the Docker image. **Required** means that the backend does not start without it.

| Variable | Needed online | Meaning |
| --- | --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | required | As in `.env.neon` |
| `JWT_SECRET` | required | Signs the logins. Render makes one. Never use the local one. A new value logs everybody out |
| `FRONTEND_BASE_URL` | required | Start of the links in emails |
| `CORS_ALLOWED_ORIGINS` | required | Exact addresses that may call the API, separated by commas |
| `MAIL_FROM` | required | The confirmed sender at Brevo |
| `BREVO_API_KEY` | required | Not needed with `MAIL_PROVIDER=smtp` |
| `SUPABASE_URL`, `SUPABASE_SECRET_KEY` | required | Not needed with `STORAGE_TYPE=local`, but Render deletes local files at every restart |
| `SUPABASE_BUCKET` | optional | `resumes` |
| `FIRST_TPO_NAME`, `FIRST_TPO_EMAIL`, `FIRST_TPO_PASSWORD` | first start | Create one account, only while there is no placement office account |
| `DEMO_PASSWORD` | optional, once | Creates `student@demo.invalid` and `company@demo.invalid` |
| `NOTIFICATION_EMAILS_PER_DAY` | optional | `200`. `0` means no limit |
| `REGISTRATION_MAX_PER_IP`, `PASSWORD_RESET_MAX_PER_IP` | optional | `20` in 15 minutes. A campus often shares one address, so raise them for the day on which many students start |
| `LOGIN_MAX_FAILURES_PER_IP` | optional | `100` wrong passwords in 15 minutes |
| `CLIENT_IP_HEADER` | optional | `CF-Connecting-IP`. The header with the visitor's address |
| `DB_POOL_SIZE`, `SERVER_THREADS` | optional | `5`, `20` |
| `PORT` | set by Render | |

The website has only `VITE_API_BASE_URL`. It is public.

## Checklist after the deployment

- [ ] `/api/health` and `/api/health/ready` answer `{"status":"UP"}`, and `http://` leads to `https://`
- [ ] Log in as the placement office, then reload the page on an inner address such as `/tpo/students`
- [ ] Register with a real address: the email arrives, the link opens the website, the login works
- [ ] "Forgot password" works, and the old session ends
- [ ] Upload a resume and **preview it in Chrome and Firefox** as the student and as the placement office
- [ ] In Supabase, the file's public address (`/storage/v1/object/public/resumes/…`) does not show the file
- [ ] Restart the service in Render: the resume is still there
- [ ] Create a slot at 9:00 am: every page and email shows 9:00 am, and the audit log shows the present time in India
- [ ] The visitor's address is right. Enter a wrong password 10 times for an account on the computer, until "Too many" appears. On a phone
      with mobile data, the same account must still say "Invalid email or password". If the phone is blocked too, everybody shares one
      address: raise the limits and check `CLIENT_IP_HEADER`
- [ ] The address cannot be invented. On the blocked computer this must still print 429:

      ```bash
      curl -s -o /dev/null -w '%{http_code}\n' -H 'CF-Connecting-IP: 203.0.113.9' -H 'Content-Type: application/json' \
        -d '{"email":"THE-SAME-ACCOUNT","password":"wrong"}' https://YOUR-SERVICE.onrender.com/api/auth/login
      ```
- [ ] The browser's console shows no error on the dashboard, the analytics and the resume preview
- [ ] The `FIRST_TPO_` and `DEMO_PASSWORD` variables are deleted
- [ ] A backup ran, and you restored it once

## Later versions

1. A change of the database is a new file such as `V8__what_it_does.sql` in `backend/src/main/resources/db/migration/`.
   Never edit a file that has run: Flyway notices it and the backend does not start.
2. Test with `bash scripts/test-isolated.sh`, then run `bash scripts/db.sh local migrate`.
3. Merge into `main` after GitHub Actions is green and start a backup. Then press **Manual Deploy** in Render. The backend runs the new migration
   before it answers requests. Vercel deploys the website by itself.
   If the new website needs the new backend, the backend must be first: before merging, tell Vercel not to build (**Settings, Git, Ignored
   Build Step**). Merge, deploy Render, check `/api/health/ready`, then allow builds again and **Redeploy** the newest commit in Vercel.
4. If the new version fails, Render keeps the old one, and **Rollback** returns to an earlier one. A migration is not undone by that, so write
   migrations that the previous version can live with: add first, remove one version later.

## Limits of the free plans

- **The backend sleeps** after 15 minutes without a visitor. The first visitor then waits a minute or two; the website says so. While it sleeps,
  no notification email is sent and no offer is marked as expired. Both are caught up after the start, and a late answer to an offer is refused anyway.
- **Supabase pauses** a free project after about a week with little activity. Uploads and downloads then fail until you press **Restore** in its
  dashboard. Nothing is lost. Supabase sends an email before.
- **Neon** sleeps after 5 minutes and wakes up in about a second. It allows 1 GB, and it can go back at most 6 hours, so use the backups.
- Do not keep the services awake with a tool that calls them all the time. It uses up the free hours.
- Limits against guessing passwords are kept in memory. They start again after a restart and work for one copy of the backend.
