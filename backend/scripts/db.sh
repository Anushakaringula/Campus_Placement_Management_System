#!/usr/bin/env bash
# Checks and migrates a database with Flyway.
#
#   scripts/db.sh local check      compares the schema with the migrations. Changes nothing
#   scripts/db.sh local info       lists the migrations and which have run. Changes nothing
#   scripts/db.sh local baseline   once, for a database made by hand from 001 to 012: marks V1 as done
#   scripts/db.sh local migrate    runs the migrations that are missing
#   scripts/db.sh neon check|info|migrate
#
# "local" reads backend/.env and "neon" reads backend/.env.neon, so the two never mix. Both are ignored by Git.
# Passwords are never printed. baseline and migrate ask for the name of the database first.
set -euo pipefail
cd "$(dirname "$0")/.."

fail() { echo "$*" >&2; exit 1; }

TARGET="${1:-}" ACTION="${2:-}"
case "$TARGET" in
  local) FILE=.env ;;
  neon) FILE=.env.neon ;;
  *) sed -n '2,13s/^# \{0,1\}//p' "$0"; exit 1 ;;
esac
[ -f "$FILE" ] || fail "backend/$FILE is missing. Copy backend/$FILE.example and fill it in"

# Reads one value as plain text. The file is never executed. $2 is the default.
value() {
  local line
  line="$(grep -E "^[[:space:]]*$1=" "$FILE" | tail -1 | tr -d '\r' || true)"
  [ -n "$line" ] && printf '%s' "${line#*=}" || printf '%s' "${2:-}"
}

URL="$(value DB_URL jdbc:postgresql://localhost:5432/campus_placement)"
USER_NAME="$(value DB_USERNAME placement_user)"
PASSWORD="$(value DB_PASSWORD)"
[ -n "$PASSWORD" ] || fail "DB_PASSWORD is missing in backend/$FILE"
[[ "$URL" =~ ^jdbc:postgresql://([^/:?@]+)(:([0-9]+))?/([^?]+)(\?.*)?$ ]] ||
  fail "DB_URL in backend/$FILE must look like jdbc:postgresql://host/database?sslmode=... without a user or password"
HOST="${BASH_REMATCH[1]}" PORT="${BASH_REMATCH[3]:-5432}" DATABASE="${BASH_REMATCH[4]}"

if [ "$TARGET" = local ]; then
  [[ "$HOST" =~ ^(localhost|127\.0\.0\.1)$ ]] || fail "backend/.env points to $HOST, which is not this computer"
else
  [[ "$HOST" =~ ^(localhost|127\.0\.0\.1)$ ]] && fail "backend/.env.neon points to this computer"
  [[ "$HOST" == *-pooler* ]] && fail "Use Neon's direct address: the one without -pooler in its name"
  [[ "$URL" == *sslmode=verify-full* ]] || fail "DB_URL in backend/.env.neon needs sslmode=verify-full"
  export PGSSLMODE=verify-full PGSSLROOTCERT="${PGSSLROOTCERT:-/etc/ssl/certs/ca-certificates.crt}"
fi

export PGHOST="$HOST" PGPORT="$PORT" PGUSER="$USER_NAME" PGPASSWORD="$PASSWORD" PGDATABASE="$DATABASE" PGCONNECT_TIMEOUT=30

# The server itself refuses every change in such a session.
read_only() { PGOPTIONS='-c default_transaction_read_only=on' "$@"; }
ask() { read_only psql -X -At -v ON_ERROR_STOP=1 -c "$1"; }

flyway() {
  FLYWAY_URL="$URL" FLYWAY_USER="$USER_NAME" FLYWAY_PASSWORD="$PASSWORD" \
    bash ./mvnw -q initialize "org.flywaydb:flyway-maven-plugin:$1" -Dorg.slf4j.simpleLogger.log.org.flywaydb=info
}

confirm() {
  echo "$1"
  read -r -p "Type the name of the database ($DATABASE) to go on: " answer
  [ "$answer" = "$DATABASE" ] || fail "Nothing was changed."
}

connection() {
  echo "Host:      $HOST"
  ask "SELECT 'Database:  ' || current_database() || E'\nUser:      ' || current_user
    || E'\nServer:    PostgreSQL ' || current_setting('server_version')"
  # Asked on this side. The server's pg_stat_ssl says "no" on Neon, because Neon's proxy ends the encryption.
  local tls
  tls="$(read_only psql -X -c '\conninfo' | grep -oE 'TLSv[0-9.]+' | head -1 || true)"
  echo "Encrypted: ${tls:-no}"
  [ "$TARGET" = local ] || [ -n "$tls" ] || fail "The connection to Neon is not encrypted. Nothing was changed"
}

history_exists() { [ "$(ask "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL")" = t ]; }
tables() { ask "SELECT count(*) FROM pg_tables WHERE schemaname = 'public'"; }

# Builds the expected schema in a throwaway server and compares. Your database is only read. Sets PROBLEMS.
# Never call this with "||" or "if": bash would then go on after a failed command inside it.
PROBLEMS=1
compare() {
  local version=1 bin dir
  if history_exists; then
    version="$(ask "SELECT max(version::int) FROM flyway_schema_history WHERE success AND version IS NOT NULL")"
  fi
  bin="$(ls -d /usr/lib/postgresql/*/bin 2>/dev/null | sort -V | tail -1)"
  [ -x "$bin/initdb" ] || fail "The comparison needs a local PostgreSQL server installation"
  dir="$(mktemp -d)"
  # shellcheck disable=SC2064
  trap "'$bin/pg_ctl' -D '$dir/data' -m immediate stop >/dev/null 2>&1 || true; rm -rf '$dir'" EXIT

  read_only "$bin/pg_dump" --schema-only --no-owner --no-privileges --exclude-table='public.flyway_schema_history*' >"$dir/yours.sql" ||
    fail "The schema could not be read. pg_dump must not be older than the server"

  "$bin/initdb" -D "$dir/data" -U postgres -A trust >/dev/null
  "$bin/pg_ctl" -D "$dir/data" -l "$dir/log" -w start -o "-p 5432 -k $dir -c listen_addresses=" >/dev/null
  local clean=(env -u PGPASSWORD -u PGSSLMODE -u PGSSLROOTCERT PGHOST="$dir" PGPORT=5432 PGUSER=postgres)
  "${clean[@]}" "$bin/createdb" yours
  "${clean[@]}" "$bin/createdb" expected
  "${clean[@]}" "$bin/psql" -Xq -v ON_ERROR_STOP=1 -d yours -c 'DROP SCHEMA public' >/dev/null
  { echo 'CREATE SCHEMA IF NOT EXISTS public;'; grep -v '^CREATE SCHEMA public;' "$dir/yours.sql"; } |
    "${clean[@]}" "$bin/psql" -Xq -v ON_ERROR_STOP=1 -d yours >/dev/null
  local file
  for file in $(ls src/main/resources/db/migration/V*.sql | sort -V); do
    [ "$(basename "$file" | sed -E 's/^V([0-9]+)__.*/\1/')" -le "$version" ] || continue
    "${clean[@]}" "$bin/psql" -Xq -v ON_ERROR_STOP=1 -d expected -f "$file" >/dev/null
  done
  local name
  for name in yours expected; do
    # Loaded and dumped again, so that both are written in the same way.
    "${clean[@]}" "$bin/pg_dump" --schema-only --no-owner --no-privileges -d "$name" |
      grep -vE '^(--|\\|SET |SELECT pg_catalog|COMMENT ON SCHEMA|CREATE SCHEMA|CREATE EXTENSION|COMMENT ON EXTENSION|$)' >"$dir/$name.txt"
  done

  # An additional extension, such as pgcrypto for making a password hash by hand, does no harm.
  [ -s "$dir/expected.txt" ] && [ -s "$dir/yours.txt" ] || fail "The comparison did not work. Nothing was changed"
  local problems=0
  if diff "$dir/expected.txt" "$dir/yours.txt" >"$dir/diff"; then
    echo "Schema:    identical to the migrations up to V$version"
  else
    echo "Schema:    DIFFERENT. Lines with < are missing in your database, lines with > are only there:"
    head -60 "$dir/diff"
    problems=1
  fi
  if [ "$(ask "SELECT count(*) FROM placement_policies WHERE id = 1" 2>/dev/null)" != 1 ]; then
    echo "Data:      the placement policy row of migration 011 is missing"; problems=1
  fi
  if [ "$(ask "SELECT count(*) >= 9 FROM branches" 2>/dev/null)" != t ]; then
    echo "Data:      the branches of migration 004 are missing"; problems=1
  fi
  PROBLEMS="$problems"
}

case "$ACTION" in
  check)
    connection
    if [ "$(tables)" = 0 ]; then echo "Schema:    empty. \"migrate\" creates everything"; exit 0; fi
    if history_exists; then echo "Flyway:    in use"; else echo "Flyway:    not used here yet"; fi
    if [ "$TARGET" = neon ]; then flyway validate && echo "Migrations: valid"; else compare; exit "$PROBLEMS"; fi
    ;;
  info) connection; flyway info ;;
  baseline)
    [ "$TARGET" = local ] || fail "Only for the database that was made by hand. Neon starts empty: use migrate"
    connection
    history_exists && fail "Flyway is in use here already. Use migrate"
    [ "$(tables)" = 0 ] && fail "This database is empty. Use migrate"
    compare
    [ "$PROBLEMS" = 0 ] || fail "Not marked: a database that differs from V1 would never get what it lacks. Run the missing files of db/migrations first"
    confirm "This adds the table flyway_schema_history and marks V1 as done. No other table or row changes."
    flyway baseline
    echo "Done. Next: scripts/db.sh local migrate"
    ;;
  migrate)
    connection
    if [ "$(tables)" != 0 ] && ! history_exists; then
      [ "$TARGET" = local ] && fail "Run \"scripts/db.sh local baseline\" first"
      fail "This Neon database is not empty, but Flyway did not create it. Nothing was changed"
    fi
    confirm "This runs all missing migrations in this database."
    flyway migrate
    flyway info
    ;;
  *) fail "Unknown action. Run scripts/db.sh without arguments for help" ;;
esac
