#!/usr/bin/env bash
# Tests scripts/db.sh and the migrations with throwaway databases: a new one, one that was made by hand, and
# databases that must be refused. Your real database and backend/.env are not used.
#
# Optional: OLD_SCHEMA=file.sql builds the hand-made database from that file and db/migrations/004 to 012.
set -euo pipefail
cd "$(dirname "$0")/.."

PORT="${TEST_DB_PORT:-55436}"
KEY=resumes/0f8fad5b-d9cb-469f-a165-70867728950e.pdf
BIN="$(ls -d /usr/lib/postgresql/*/bin | sort -V | tail -1)"
DIR="$(mktemp -d)"
STORAGE=
cleanup() { [ -z "$STORAGE" ] || kill "$STORAGE" 2>/dev/null || true; "$BIN/pg_ctl" -D "$DIR/data" -m immediate stop >/dev/null 2>&1 || true; rm -rf "$DIR"; }
trap cleanup EXIT

"$BIN/initdb" -D "$DIR/data" -U placement_user -A trust >/dev/null
"$BIN/pg_ctl" -D "$DIR/data" -l "$DIR/log" -w start -o "-p $PORT -k $DIR -c listen_addresses=127.0.0.1" >/dev/null
sql() { "$BIN/psql" -XqAt -v ON_ERROR_STOP=1 -h 127.0.0.1 -p "$PORT" -U placement_user -d "$@"; }

# db.sh reads the .env next to it, so it runs in a copy that has its own.
mkdir -p "$DIR/app/src/main"
cp -r scripts pom.xml mvnw .mvn "$DIR/app/"
cp -r src/main/resources "$DIR/app/src/main/"
use() { printf 'DB_URL=jdbc:postgresql://localhost:%s/%s\nDB_USERNAME=placement_user\nDB_PASSWORD=unused\n' "$PORT" "$1" >"$DIR/app/.env"; }
db() { bash "$DIR/app/scripts/db.sh" local "$@"; }
expect() { grep -q "$2" <<<"$1" || { echo "FAILED: expected \"$2\" in:"; echo "$1"; exit 1; }; }
refused() { local out; if out="$("$@" 2>&1)"; then echo "FAILED: not refused: $*"; echo "$out"; exit 1; fi; printf '%s' "$out"; }

echo "1. A new database"
sql postgres -c 'CREATE DATABASE fresh'; use fresh
expect "$(db check)" 'empty'
expect "$(refused db baseline)" 'is empty'
expect "$(refused db migrate <<<'wrong')" 'Nothing was changed'
[ "$(sql fresh -c "SELECT count(*) FROM pg_tables WHERE schemaname='public'")" = 0 ]
db migrate <<<'fresh' >/dev/null
expect "$(db check)" 'identical'
[ "$(sql fresh -c 'SELECT count(*) FROM branches')/$(sql fresh -c 'SELECT placement_starts_at || placed_students FROM placement_policies')" = '9/SELECTIONNO_JOBS' ]
[ "$(sql fresh -c 'SELECT count(*) FROM users')" = 0 ]
db migrate <<<'fresh' >/dev/null # a second time does nothing

echo "2. A database that was made by hand, with data"
sql postgres -c 'CREATE DATABASE handmade'; use handmade
if [ -n "${OLD_SCHEMA:-}" ]; then
  sql handmade -f "$OLD_SCHEMA" >/dev/null
  for file in db/migrations/00[4-9]_*.sql db/migrations/01*.sql; do sql handmade -f "$file" >/dev/null; done
else
  sql handmade -f src/main/resources/db/migration/V1__baseline.sql >/dev/null
fi
sql handmade -c "INSERT INTO users (name, email, password, role) SELECT 'Test '||i, 'u'||i||'@example.com', 'x', 'STUDENT' FROM generate_series(1,50) i" -c 'CREATE EXTENSION pgcrypto'
rows() { sql handmade -c "SELECT string_agg(t.x, ',' ORDER BY t.x) FROM (SELECT relname||':'||(xpath('/row/c/text()', query_to_xml('SELECT count(*) c, md5(string_agg(t::text, '''' ORDER BY t::text)) m FROM '||relname||' t', false, true, '')))[1]::text x FROM pg_class WHERE relkind='r' AND relnamespace='public'::regnamespace AND relname NOT IN ('flyway_schema_history','pending_registrations')) t"; sql handmade -c 'SELECT md5(string_agg(u::text, chr(10) ORDER BY id)) FROM users u'; }
before="$(rows)"
expect "$before" 'users:'
expect "$(refused db migrate <<<'handmade')" 'baseline'
db baseline <<<'handmade' >/dev/null
expect "$(refused db baseline <<<'handmade')" 'already'
db migrate <<<'handmade' >/dev/null
expect "$(db check)" 'identical'
[ "$(rows)" = "$before" ] || { echo 'FAILED: rows changed'; exit 1; }
[ "$(sql handmade -c "SELECT string_agg(version||type, ',' ORDER BY installed_rank) FROM flyway_schema_history" | cut -c1-9)" = '1BASELINE' ]

echo "3. An incomplete database is not accepted"
sql postgres -c 'CREATE DATABASE incomplete'; use incomplete
sql incomplete -f src/main/resources/db/migration/V1__baseline.sql -c 'DROP INDEX idx_email_due' >/dev/null
expect "$(refused db baseline <<<'incomplete')" 'Not marked'
[ -z "$(sql incomplete -c "SELECT to_regclass('flyway_schema_history')")" ]

echo "4. The backup and the restore"
[ -x scripts/backup.sh ] && command -v gpg >/dev/null && {
  sql handmade -c "INSERT INTO students (user_id, roll_number, branch, graduation_year) SELECT id, 'B000001', 'CSE', 2027 FROM users LIMIT 1" \
    -c "INSERT INTO resumes (student_id, version, file_name, size_bytes, sha256, storage_key, is_default, uploaded_at) SELECT id, 1, 'cv.pdf', 7, repeat('0', 64), '$KEY', true, now() FROM students"
  before="$(rows)"
  # A small stand-in for Supabase Storage: keeps files in a folder and wants the key.
  mkdir -p "$DIR/bucket/resumes"; printf 'the pdf' >"$DIR/bucket/$KEY"
  python3 -I - "$DIR/bucket" "$((PORT + 1))" <<'PY' &
import http.server, os, sys
class Handler(http.server.BaseHTTPRequestHandler):
    def path_of(self, prefix):
        return os.path.join(sys.argv[1], self.path.removeprefix(prefix)) if self.path.startswith(prefix) and self.headers['apikey'] == 'sb_secret_test' else None
    def answer(self, status, body=b''):
        self.send_response(status); self.send_header('Content-Length', str(len(body))); self.end_headers(); self.wfile.write(body)
    def do_GET(self):
        path = self.path_of('/storage/v1/object/authenticated/resumes/')
        self.answer(200, open(path, 'rb').read()) if path and os.path.exists(path) else self.answer(400)
    def do_POST(self):
        path, body = self.path_of('/storage/v1/object/resumes/'), self.rfile.read(int(self.headers['Content-Length']))
        if not path or os.path.exists(path): return self.answer(400)
        open(path, 'wb').write(body); self.answer(200)
    def log_message(self, *args): pass
http.server.HTTPServer(('127.0.0.1', int(sys.argv[2])), Handler).serve_forever()
PY
  STORAGE=$!
  export BACKUP_PASSPHRASE='test passphrase' SUPABASE_URL="http://127.0.0.1:$((PORT + 1))" SUPABASE_SECRET_KEY=sb_secret_test PG_BIN="$BIN"
  for _ in $(seq 50); do (exec 3<>"/dev/tcp/127.0.0.1/$((PORT + 1))") 2>/dev/null && break; sleep 0.1; done
  DB_URL="jdbc:postgresql://127.0.0.1:$PORT/handmade" DB_USERNAME=placement_user DB_PASSWORD=unused \
    bash scripts/backup.sh "$DIR/backup.gpg" >/dev/null
  if grep -qa 'example.com' "$DIR/backup.gpg"; then echo 'FAILED: the backup is not encrypted'; exit 1; fi
  sql postgres -c 'CREATE DATABASE restored'
  rm "$DIR/bucket/$KEY"
  DB_URL="jdbc:postgresql://127.0.0.1:$PORT/restored" DB_USERNAME=placement_user DB_PASSWORD=unused \
    bash scripts/restore.sh "$DIR/backup.gpg" "$DIR/files" <<<'restored' >/dev/null
  use restored
  [ "$(cat "$DIR/files/$KEY")/$(cat "$DIR/bucket/$KEY")" = 'the pdf/the pdf' ]
  expect "$(db check)" 'identical'
  [ "$(sql restored -c 'SELECT md5(string_agg(u::text, chr(10) ORDER BY id)) FROM users u')" = "$(tail -1 <<<"$before")" ]
  expect "$(refused env DB_URL="jdbc:postgresql://127.0.0.1:$PORT/restored" DB_USERNAME=placement_user DB_PASSWORD=unused \
    bash scripts/restore.sh "$DIR/backup.gpg" "$DIR/files2")" 'not empty'
}
echo "5. A database with data from before V3"
MIGRATIONS="$DIR/app/src/main/resources/db/migration"
mkdir "$DIR/later"; mv "$MIGRATIONS"/V[3-9]__*.sql "$DIR/later/"
data() {
  sql "$1" <<'SQL'
INSERT INTO users (name, email, password, role) VALUES ('Rep', 'rep@example.com', 'x', 'COMPANY'),
  ('One', 'one@example.com', 'x', 'STUDENT'), ('Two', 'two@example.com', 'x', 'STUDENT'), ('Three', 'three@example.com', 'x', 'STUDENT');
INSERT INTO companies (user_id, company_name) VALUES (1, 'Company');
INSERT INTO students (user_id, roll_number, branch, graduation_year) SELECT id, 'B00000' || id, 'CSE', 2027 FROM users WHERE role = 'STUDENT';
INSERT INTO jobs (company_id, title, status) VALUES (1, 'First', 'PUBLISHED'), (1, 'Second', 'PUBLISHED');
INSERT INTO applications (student_id, job_id, status) VALUES (1, 1, 'SHORTLISTED'), (1, 2, 'SHORTLISTED'), (2, 1, 'REJECTED'), (3, 1, 'REJECTED');
INSERT INTO audit_logs (occurred_at, actor_id, actor_name, actor_role, action, resource_type, resource_id, resource_label, new_state) VALUES
  ('2026-01-01', 1, 'Rep', 'COMPANY', 'APPLICATION_REJECTED', 'APPLICATION', 3, 'x', '{"status": "REJECTED"}'),
  ('2026-02-01', 1, 'Rep', 'COMPANY', 'APPLICATION_REJECTED', 'APPLICATION', 3, 'x', '{"status": "REJECTED", "reason": "Failed the test"}');
INSERT INTO interviews (application_id, round_name, scheduled_at, mode, venue, status) VALUES
  (1, 'A', '2099-01-01 10:00', 'OFFLINE', 'Lab', 'SCHEDULED'), (2, 'B', '2099-01-01 10:30', 'OFFLINE', 'Lab', 'SCHEDULED'),
  (1, 'C', '2099-01-01 10:30', 'OFFLINE', 'Lab', 'CANCELLED'), (1, 'D', '2099-01-01 11:30', 'OFFLINE', 'Lab', 'SCHEDULED');
SQL
}
for name in overlapping invalid; do sql postgres -c "CREATE DATABASE $name"; use "$name"; db migrate <<<"$name" >/dev/null; data "$name"; done
sql invalid -c "UPDATE jobs SET status = 'OPEN' WHERE id = 1"
mv "$DIR/later/"*.sql "$MIGRATIONS/"
version() { sql "$1" -c "SELECT max(version::int) FROM flyway_schema_history WHERE success"; }
old_columns() { sql "$1" -c 'SELECT id, application_id, round_name, scheduled_at, mode, venue, status, round_id FROM interviews ORDER BY id' \
  -c 'SELECT id, company_id, title, status FROM jobs ORDER BY id' -c 'SELECT id, student_id, job_id, status, applied_at FROM applications ORDER BY id'; }

# A value that no enum knows stops V3. Nothing is corrected silently.
use invalid; before="$(old_columns invalid)"
refused db migrate <<<'invalid' >/dev/null
[ "$(version invalid)" = 2 ] && [ "$(old_columns invalid)" = "$before" ] || { echo 'FAILED: V3 was not undone'; exit 1; }

# Overlapping interviews stop V7 and are named. The migrations before it stay.
use overlapping; before="$(old_columns overlapping)"
expect "$(refused db migrate <<<'overlapping')" 'overlap: 1 and 2'
[ "$(version overlapping)" = 6 ] && [ "$(old_columns overlapping)" = "$before" ] || { echo 'FAILED: V7 was not undone'; exit 1; }
[ -z "$(sql overlapping -c "SELECT 1 FROM information_schema.columns WHERE table_name = 'interviews' AND column_name = 'student_id'")" ]

# After somebody has decided, it goes on.
sql overlapping -c "UPDATE interviews SET status = 'CANCELLED' WHERE id = 2"
db migrate <<<'overlapping' >/dev/null
expect "$(db check)" 'identical'
[ "$(sql overlapping -c "SELECT string_agg(student_id || ':' || duration_minutes, ',' ORDER BY id) FROM interviews")" = '1:60,1:60,1:60,1:60' ]
[ "$(sql overlapping -c 'SELECT rejection_reason, rejected_by, rejected_at FROM applications WHERE id = 3')" = 'Failed the test|1|2026-02-01 00:00:00' ]
[ "$(sql overlapping -c 'SELECT count(*) FROM applications WHERE num_nonnulls(rejection_reason, rejected_by, rejected_at) > 0')" = 1 ]
[ "$(sql overlapping -c 'SELECT count(vacancies) FROM jobs')" = 0 ]
# The version of the backend before V3 does not know the new columns. It must still be able to write.
sql overlapping -c "UPDATE applications SET status = 'REJECTED' WHERE id = 2" -c "INSERT INTO jobs (company_id, title, status) VALUES (1, 'Old', 'DRAFT')" \
  -c "INSERT INTO interviews (application_id, round_name, scheduled_at, mode, venue, status) VALUES (1, 'E', '2099-01-01 13:00', 'OFFLINE', 'Lab', 'SCHEDULED')"

echo "All migration tests passed"
