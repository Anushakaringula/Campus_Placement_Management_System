#!/usr/bin/env bash
# Writes one encrypted file with the whole database and, if SUPABASE_URL is set, all resumes.
#
#   scripts/backup.sh backup.gpg
#
# Reads DB_URL, DB_USERNAME, DB_PASSWORD, BACKUP_PASSPHRASE and the SUPABASE_ variables from the environment.
# SKIP_FILES=true leaves the resumes out. Without the passphrase nobody can read the file, including you.
set -euo pipefail

OUT="${1:?Name the file to write}"
: "${DB_URL:?}" "${DB_USERNAME:?}" "${DB_PASSWORD:?}" "${BACKUP_PASSPHRASE:?}"
BIN="${PG_BIN:+$PG_BIN/}"
DIR="$(mktemp -d)"
trap 'rm -rf "$DIR"' EXIT
umask 077

[[ "$DB_URL" =~ ^jdbc:postgresql://([^/:?@]+)(:([0-9]+))?/([^?]+)(\?.*)?$ ]] || { echo "DB_URL is not valid" >&2; exit 1; }
export PGHOST="${BASH_REMATCH[1]}" PGPORT="${BASH_REMATCH[3]:-5432}" PGDATABASE="${BASH_REMATCH[4]}"
export PGUSER="$DB_USERNAME" PGPASSWORD="$DB_PASSWORD" PGCONNECT_TIMEOUT=60
if [[ "$DB_URL" == *sslmode=verify-full* ]]; then
  export PGSSLMODE=verify-full PGSSLROOTCERT="${PGSSLROOTCERT:-/etc/ssl/certs/ca-certificates.crt}"
fi

mkdir "$DIR/backup"
"${BIN}pg_dump" --format=custom --no-owner --no-privileges --file="$DIR/backup/database.dump"

if [ -n "${SUPABASE_URL:-}" ] && [ "${SKIP_FILES:-false}" != true ]; then
  : "${SUPABASE_SECRET_KEY:?}"
  # In a file, so the key is not visible in the list of processes.
  { echo "header = \"apikey: $SUPABASE_SECRET_KEY\""
    [[ "$SUPABASE_SECRET_KEY" != eyJ* ]] || echo "header = \"Authorization: Bearer $SUPABASE_SECRET_KEY\""; } >"$DIR/curl"
  # The database knows every file that belongs to a resume.
  "${BIN}psql" -XAt -v ON_ERROR_STOP=1 -c 'SELECT storage_key FROM resumes ORDER BY id' >"$DIR/keys"
  while read -r key; do
    [[ "$key" =~ ^[a-z]+/[0-9a-f-]{36}\.[a-z]{1,5}$ ]] || { echo "Unexpected storage key" >&2; exit 1; }
    mkdir -p "$DIR/backup/files/$(dirname "$key")"
    curl -fsS --retry 3 --max-time 120 -K "$DIR/curl" -o "$DIR/backup/files/$key" \
      "${SUPABASE_URL%/}/storage/v1/object/authenticated/${SUPABASE_BUCKET:-resumes}/$key"
  done <"$DIR/keys"
  echo "Resumes: $(wc -l <"$DIR/keys")"
fi

tar -C "$DIR" -czf "$DIR/backup.tar.gz" backup
gpg --batch --yes --quiet --homedir "$(mktemp -d -p "$DIR")" --pinentry-mode loopback --passphrase-fd 3 \
  --symmetric --cipher-algo AES256 --output "$OUT" "$DIR/backup.tar.gz" 3<<<"$BACKUP_PASSPHRASE"
echo "Backup written: $(du -h "$OUT" | cut -f1)"
