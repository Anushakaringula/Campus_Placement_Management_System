#!/usr/bin/env bash
# Restores a backup of scripts/backup.sh into a new, EMPTY database, and unpacks the resumes into a folder.
# With SUPABASE_URL and SUPABASE_SECRET_KEY it also uploads them to the bucket. Existing files are not replaced.
#
#   scripts/restore.sh backup.gpg folder-for-the-resumes
#
# Reads DB_URL, DB_USERNAME, DB_PASSWORD and BACKUP_PASSPHRASE from the environment. A database with tables is refused.
set -euo pipefail

IN="${1:?Name the backup file}" FILES="${2:?Name a folder for the resumes}"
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

if [ "$("${BIN}psql" -XAt -v ON_ERROR_STOP=1 -c "SELECT count(*) FROM pg_tables WHERE schemaname = 'public'")" != 0 ]; then
  echo "The database $PGDATABASE is not empty. Nothing was changed. Restore into a new one" >&2
  exit 1
fi

gpg --batch --quiet --homedir "$(mktemp -d -p "$DIR")" --pinentry-mode loopback --passphrase-fd 3 \
  --decrypt --output "$DIR/backup.tar.gz" "$IN" 3<<<"$BACKUP_PASSPHRASE"
tar -C "$DIR" -xzf "$DIR/backup.tar.gz"

echo "Restore into $PGDATABASE on $PGHOST."
read -r -p "Type the name of the database to go on: " answer
[ "$answer" = "$PGDATABASE" ] || { echo "Nothing was changed." >&2; exit 1; }

"${BIN}pg_restore" --no-owner --no-privileges --exit-on-error --single-transaction -d "$PGDATABASE" "$DIR/backup/database.dump"
mkdir -p "$FILES"
[ ! -d "$DIR/backup/files" ] || cp -r "$DIR/backup/files/." "$FILES/"
echo "Restored. Resumes in $FILES: $(find "$FILES" -type f | wc -l)"

if [ -n "${SUPABASE_URL:-}" ]; then
  : "${SUPABASE_SECRET_KEY:?}"
  { echo "header = \"apikey: $SUPABASE_SECRET_KEY\""
    [[ "$SUPABASE_SECRET_KEY" != eyJ* ]] || echo "header = \"Authorization: Bearer $SUPABASE_SECRET_KEY\""; } >"$DIR/curl"
  failed=0
  while read -r key; do
    curl -fsS --max-time 120 -K "$DIR/curl" -H 'Content-Type: application/pdf' --data-binary "@$DIR/backup/files/$key" -o /dev/null \
      "${SUPABASE_URL%/}/storage/v1/object/${SUPABASE_BUCKET:-resumes}/$key" || { echo "Not uploaded: $key" >&2; failed=1; }
  done < <([ ! -d "$DIR/backup/files" ] || find "$DIR/backup/files" -type f -printf '%P\n')
  [ "$failed" = 0 ] || { echo "Some resumes were not uploaded, perhaps because the bucket has them already" >&2; exit 1; }
  echo "Resumes uploaded."
fi
