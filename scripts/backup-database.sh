#!/usr/bin/env bash
# Copies the database into one file and proves the copy works by restoring it into a throwaway
# PostgreSQL. The weekly Action (.github/workflows/weekly.yml) runs it; needs only Docker.
#
#   BACKUP_DATABASE_URL=postgresql://user:password@host/lfae scripts/backup-database.sh lfae.dump
#
# This repository's logs are public: print names and totals, never a row.

set -euo pipefail

: "${BACKUP_DATABASE_URL:?Set BACKUP_DATABASE_URL to the address of the database to copy}"
FILE=${1:?Say which file to write, for example lfae.dump}
CONTAINER=lfae-backup-check

cleanup() {
  docker rm -f "$CONTAINER" >/dev/null 2>&1 || true
}
trap cleanup EXIT
cleanup

# postgresql://user:password@<host>/lfae?... → <host>
host=${BACKUP_DATABASE_URL#*@}
host=${host%%[/:?]*}

# quietly <what> <command...>: if it fails, shows its errors without the lines that quote a row nor
# the database's address
quietly() {
  local what=$1 errors
  shift
  if ! errors=$("$@" 2>&1 >/dev/null); then
    echo "FAIL  $what:"
    errors=${errors//"$host"/(hidden)}
    sed -E '/DETAIL:|CONTEXT:|^COPY/d; s/ \([0-9a-f.:]+\), port/, port/' <<<"$errors" | head -20
    exit 1
  fi
  echo "  ok    $what"
}

# The same version as production: an older pg_dump refuses a newer database. No port is opened, so
# only this script reaches it
docker run -d --name "$CONTAINER" -e POSTGRES_HOST_AUTH_METHOD=trust postgres:18 >/dev/null
# Over TCP: while the image prepares itself, PostgreSQL only answers through its local socket
for _ in $(seq 1 60); do
  docker exec "$CONTAINER" pg_isready -q -h 127.0.0.1 -U postgres && break
  sleep 1
done

# Without the sessions' rows: whoever got the file could use them to enter the dashboard
export BACKUP_DATABASE_URL
quietly "the database was copied" docker exec -e BACKUP_DATABASE_URL "$CONTAINER" sh -c \
  'pg_dump --dbname="$BACKUP_DATABASE_URL" --format=custom --no-owner --no-privileges \
    --exclude-table-data="spring_session*" --file=/tmp/lfae.dump'

quietly "an empty database was created" docker exec "$CONTAINER" createdb -U postgres restored
quietly "the copy was restored" docker exec "$CONTAINER" \
  pg_restore -U postgres --dbname=restored --no-owner --exit-on-error /tmp/lfae.dump

ask() {
  docker exec "$CONTAINER" psql -U postgres -d restored -v ON_ERROR_STOP=1 -tA -c "$1"
}
owners=$(ask "SELECT count(*) FROM users WHERE role = 'owner'")
sessions=$(ask "SELECT count(*) FROM spring_session")
version=$(ask "SELECT max(installed_rank) || ' migrations' FROM flyway_schema_history WHERE success")
if [ "$owners" -lt 1 ] || [ "$sessions" -ne 0 ]; then
  echo "FAIL  the copy has $owners owners (at least 1 expected) and $sessions sessions (0 expected)"
  exit 1
fi
echo "  ok    it has an owner and no sessions"

quietly "the file was saved" docker cp "$CONTAINER:/tmp/lfae.dump" "$FILE"
echo "Copied: $version, $(ask 'SELECT count(*) FROM churches') churches, $(wc -c <"$FILE" | tr -d ' ') bytes"
