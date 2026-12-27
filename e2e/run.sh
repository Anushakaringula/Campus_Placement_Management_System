#!/usr/bin/env bash
# Runs the browser tests against a throwaway database, backend and production build.
# Everything is built in a temporary folder. Your real database, backend/.env and
# any servers you already have running are not used.
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$PWD"

DB_PORT="${E2E_DB_PORT:-55434}"
API_PORT="${E2E_API_PORT:-18080}"
WEB_PORT="${E2E_WEB_PORT:-5273}"
SMTP_PORT="${E2E_SMTP_PORT:-52525}"
BIN="$(ls -d /usr/lib/postgresql/*/bin | sort -V | tail -1)"
DIR="$(mktemp -d)"
PIDS=()

cleanup() {
  for pid in "${PIDS[@]}"; do kill "$pid" 2>/dev/null || true; done
  "$BIN/pg_ctl" -D "$DIR/data" -m immediate stop >/dev/null 2>&1 || true
  rm -rf "$DIR"
}
trap cleanup EXIT

wait_for() {
  for _ in $(seq 60); do curl -s -o /dev/null "$1" && return; sleep 1; done
  echo "Not reachable: $1" >&2
  tail -20 "$DIR"/*.log >&2
  exit 1
}

for port in "$DB_PORT" "$API_PORT" "$WEB_PORT" "$SMTP_PORT"; do
  if (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null; then echo "Port $port is already in use" >&2; exit 1; fi
done

echo "Building backend and frontend..."
mkdir "$DIR/backend"
cp -r backend/src backend/pom.xml backend/mvnw backend/.mvn "$DIR/backend/"
# One step at a time, to keep memory use low.
(cd "$DIR/backend" && bash ./mvnw -q -Dmaven.test.skip=true package)
# Like on the internet: the website and the API have different addresses, so CORS and the content security
# policy are tested too.
(cd frontend && VITE_API_BASE_URL="http://localhost:$API_PORT" npx vite build --outDir "$DIR/dist" --emptyOutDir --logLevel error)
[ -d e2e/node_modules ] || (cd e2e && npm ci --no-audit --no-fund)

echo "Starting the test servers..."
"$BIN/initdb" -D "$DIR/data" -U placement_user -A trust >/dev/null
"$BIN/pg_ctl" -D "$DIR/data" -l "$DIR/postgres.log" -w start \
  -o "-p $DB_PORT -k $DIR -c listen_addresses=127.0.0.1" >/dev/null
SQL=("$BIN/psql" -q -v ON_ERROR_STOP=1 -h 127.0.0.1 -p "$DB_PORT" -U placement_user)
"${SQL[@]}" -d postgres -c 'CREATE DATABASE campus_placement'
# The database stays empty: the backend creates everything with Flyway, exactly as on a new server.

(
  cd "$DIR/backend"
  export DB_URL="jdbc:postgresql://127.0.0.1:$DB_PORT/campus_placement" DB_USERNAME=placement_user DB_PASSWORD=unused
  export JWT_SECRET="$(head -c 48 /dev/urandom | base64 -w0)" SERVER_PORT="$API_PORT" SHOW_SQL=false FLYWAY_ENABLED=true
  # All tests come from one address.
  export REGISTRATION_MAX_PER_IP=1000 LOGIN_MAX_FAILURES_PER_IP=1000
  export FIRST_TPO_NAME="Test Officer" FIRST_TPO_EMAIL=tpo@example.com FIRST_TPO_PASSWORD=password12345
  # passwords.test.mjs and notifications.test.mjs receive the emails on this port. They never leave the computer.
  export MAIL_HOST=127.0.0.1 MAIL_PORT="$SMTP_PORT" MAIL_USERNAME= MAIL_PASSWORD= MAIL_FROM=noreply@example.com
  export NOTIFICATION_EMAIL_POLL_MS=1000 OFFER_EXPIRY_POLL_MS=1000
  export STORAGE_DIRECTORY="$DIR/storage" STORAGE_CLEANUP_MS=1000
  export FRONTEND_BASE_URL="http://localhost:$WEB_PORT" CORS_ALLOWED_ORIGINS="http://localhost:$WEB_PORT"
  exec java -Dspring.mail.properties.mail.smtp.auth=false \
    -Dspring.mail.properties.mail.smtp.starttls.required=false -jar target/placement-*.jar
) >"$DIR/backend.log" 2>&1 & PIDS+=($!)
(
  cd frontend
  exec node node_modules/vite/bin/vite.js preview --outDir "$DIR/dist" --port "$WEB_PORT" --strictPort
) >"$DIR/web.log" 2>&1 & PIDS+=($!)
wait_for "http://localhost:$API_PORT/api/health"
for _ in $(seq 20); do grep -q "placement office account was created" "$DIR/backend.log" && break; sleep 0.5; done
wait_for "http://localhost:$WEB_PORT/"

# One file at a time, so only one browser is open. The order matters, because they share one
# database: placement and drives check exact dashboard totals.
export E2E_STORAGE="$DIR/storage"
export E2E_URL="http://localhost:$WEB_PORT" E2E_API="http://localhost:$API_PORT/api/" E2E_DB_PORT="$DB_PORT" E2E_SMTP_PORT="$SMTP_PORT"
FAILED=0
for name in ${E2E_ONLY:-accounts placement drives interviews passwords scheduling eligibility audit notifications resumes rounds offers policies analytics calendar imports}; do
  node --test --test-reporter=spec "$ROOT/e2e/$name.test.mjs" || FAILED=1
done
exit "$FAILED"
