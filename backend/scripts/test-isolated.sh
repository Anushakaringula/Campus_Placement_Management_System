#!/usr/bin/env bash
# Runs all backend tests against a throwaway PostgreSQL server.
# Your real campus_placement database and backend/.env are not used.
set -euo pipefail
cd "$(dirname "$0")/.."

PORT="${TEST_DB_PORT:-55432}"
BIN="$(ls -d /usr/lib/postgresql/*/bin | sort -V | tail -1)"
DIR="$(mktemp -d)"

cleanup() {
  "$BIN/pg_ctl" -D "$DIR/data" -m immediate stop >/dev/null 2>&1 || true
  rm -rf "$DIR"
}
trap cleanup EXIT

"$BIN/initdb" -D "$DIR/data" -U placement_user -A trust >/dev/null
"$BIN/pg_ctl" -D "$DIR/data" -l "$DIR/log" -w start \
  -o "-p $PORT -k $DIR -c listen_addresses=127.0.0.1" >/dev/null
"$BIN/createdb" -h 127.0.0.1 -p "$PORT" -U placement_user campus_placement
# ApiTestSupport empties tables, so it first looks for this second database. A real server does not have it.
"$BIN/createdb" -h 127.0.0.1 -p "$PORT" -U placement_user isolated_test_marker

export ISOLATED_TEST_DB=true
export DB_URL="jdbc:postgresql://127.0.0.1:$PORT/campus_placement"
# The database is empty: Flyway creates everything, exactly as on a new server.
export FLYWAY_ENABLED=true SHOW_SQL=false
export DB_USERNAME=placement_user DB_PASSWORD=unused
export JWT_SECRET="$(head -c 48 /dev/urandom | base64 -w0)"

bash ./mvnw test "$@"
