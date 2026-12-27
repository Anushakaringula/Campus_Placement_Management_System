# Backup and restoration

| What | How often | Kept | Where |
| --- | --- | --- | --- |
| Neon's own history | always | 6 hours | Neon |
| The database | every night at 2:07 am | 30 days | GitHub Actions, encrypted |
| The database and all resumes | every Sunday | 30 days | GitHub Actions, encrypted |

In the worst case one day of data is lost, and up to a week of resumes. Start the backup by hand before every new version.

## Switch it on

1. Create a passphrase with `openssl rand -base64 32` and keep it in your password manager **and** on paper. Without it nobody can read a backup.
2. In Neon, make a user for the backup that can only read. In the SQL Editor of Neon, with your own password:

   ```sql
   CREATE ROLE backup_reader LOGIN PASSWORD 'choose-a-long-one';
   GRANT USAGE ON SCHEMA public TO backup_reader;
   GRANT SELECT ON ALL TABLES IN SCHEMA public TO backup_reader;
   GRANT SELECT ON ALL SEQUENCES IN SCHEMA public TO backup_reader;
   ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO backup_reader;
   ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON SEQUENCES TO backup_reader;
   ```

3. In GitHub, **Settings > Secrets and variables > Actions**, add the secrets `DB_URL` (as in `.env.neon`), `DB_USERNAME` (`backup_reader`),
   `DB_PASSWORD`, `BACKUP_PASSPHRASE`, `SUPABASE_URL` and `SUPABASE_SECRET_KEY`, and the **variable** `BACKUPS_ENABLED` with the value `true`.
4. **Actions > Encrypted backup > Run workflow**. A file appears at the end of the run.

In a public repository every signed-in GitHub user can download these files. They are encrypted with AES-256, so the passphrase must be the long
random one from step 1. With real student data, a private repository is better.

GitHub stops scheduled workflows in a public repository after 60 days without a commit and sends an email about it. Once a month, download one
backup and keep it on a drive at home, so that one lost account does not take everything.

## Restore

Never restore into the database in use. Restore into a new one, look at it, and then switch.

1. Download the backup in GitHub and unpack the zip file. You get `backup.gpg`.
2. In Neon create a new, empty database, such as `restored`.
3. The PostgreSQL programs must be at least as new as those that made the backup (version 18):

   ```bash
   sudo /usr/share/postgresql-common/pgdg/apt.postgresql.org.sh
   sudo apt-get install postgresql-client-18
   ```

4. Restore. Use the owner of the database here, not `backup_reader`. `read -s` does not show what you type:

   ```bash
   cd backend
   export PG_BIN=/usr/lib/postgresql/18/bin
   export DB_URL='jdbc:postgresql://HOST/restored?sslmode=verify-full' DB_USERNAME=neondb_owner
   read -rs -p 'Database password: ' DB_PASSWORD; export DB_PASSWORD
   read -rs -p 'Passphrase: ' BACKUP_PASSPHRASE; export BACKUP_PASSPHRASE
   bash scripts/restore.sh ~/Downloads/backup.gpg ~/restored-resumes
   ```

   A database with tables is refused. To upload the resumes into a new private bucket too, also export `SUPABASE_URL`, `SUPABASE_SECRET_KEY` and
   `SUPABASE_BUCKET`. Files that are already there are never replaced.
5. Compare a few numbers, then set the new `DB_URL` (with `&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory`) in Render and deploy.

A backup from a weekday has no resumes. Take those from the newest Sunday, or from the bucket if only the database was damaged.

`scripts/test-migrations.sh` makes a backup of a throwaway database, restores it and compares the rows. **Practise the steps above once yourself.**
