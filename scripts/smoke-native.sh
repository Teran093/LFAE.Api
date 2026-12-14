#!/usr/bin/env bash
# Builds the native image and checks it starts and answers like production would, before a deploy.
# Uses its own throwaway PostgreSQL (never lfae-db) and made-up secrets, and removes everything at
# the end. Works in Git Bash and in GitHub Actions. Needs Docker and openssl.
#
#   scripts/smoke-native.sh              build the image, then check it
#   scripts/smoke-native.sh --no-build   check the lfae-api:smoke image already built
#
# Exit code 0: every check passed. Anything else: read the FAIL lines and the API log printed below.

set -euo pipefail

IMAGE=lfae-api:smoke
NETWORK=lfae-smoke
DB=lfae-smoke-db
API=lfae-smoke-api
PORT=8090
BASE=http://localhost:$PORT
OWNER_EMAIL=owner@example.com

# Made up for this run only: nothing real ever reaches the containers
DB_PASSWORD=$(openssl rand -hex 16)
WORKER_SECRET=$(openssl rand -hex 24)
HOUSEKEEPING_TOKEN=$(openssl rand -hex 24)

failures=0

cleanup() {
  docker rm -f "$API" "$DB" >/dev/null 2>&1 || true
  docker network rm "$NETWORK" >/dev/null 2>&1 || true
}
# Runs however the script ends, even after a failed check or Ctrl+C
trap cleanup EXIT

# check <what> <expected> <actual>
check() {
  if [ "$2" = "$3" ]; then
    echo "  ok    $1"
  else
    echo "  FAIL  $1: expected $2, got $3"
    failures=$((failures + 1))
  fi
}

# status <curl arguments...>: only the HTTP status code
status() {
  curl -s -o /dev/null -w '%{http_code}' "$@"
}

cd "$(dirname "$0")/.."

if [ "${1:-}" != "--no-build" ]; then
  echo "Building $IMAGE (several minutes)..."
  docker build -q -t "$IMAGE" . >/dev/null
fi

cleanup
docker network create "$NETWORK" >/dev/null

echo "Starting a throwaway PostgreSQL..."
docker run -d --name "$DB" --network "$NETWORK" \
  -e POSTGRES_USER=lfae_admin -e POSTGRES_PASSWORD="$DB_PASSWORD" -e POSTGRES_DB=lfae \
  postgres:18 >/dev/null
until docker exec "$DB" pg_isready -U lfae_admin -d lfae >/dev/null 2>&1; do sleep 1; done

echo "Starting the API with the prod profile..."
# sslmode=disable only because this PostgreSQL has no SSL; Neon keeps prod's "require"
docker run -d --name "$API" --network "$NETWORK" -p "$PORT:8080" \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e DB_URL="jdbc:postgresql://$DB:5432/lfae" \
  -e DB_USERNAME=lfae_admin \
  -e DB_PASSWORD="$DB_PASSWORD" \
  -e SPRING_DATASOURCE_HIKARI_DATA_SOURCE_PROPERTIES_SSLMODE=disable \
  -e GOOGLE_CLIENT_ID=smoke-client-id \
  -e GOOGLE_CLIENT_SECRET=smoke-client-secret \
  -e LFAE_HOUSEKEEPING_TOKEN="$HOUSEKEEPING_TOKEN" \
  -e LFAE_WORKER_SECRET="$WORKER_SECRET" \
  -e LFAE_BOOTSTRAP_OWNER_EMAIL="$OWNER_EMAIL" \
  "$IMAGE" >/dev/null

# Up to 30 seconds: the native image starts in under one
for _ in $(seq 1 30); do
  if docker logs "$API" 2>&1 | grep -q "Started LfaeApiApplication"; then
    break
  fi
  if [ "$(docker inspect -f '{{.State.Running}}' "$API")" != "true" ]; then
    break
  fi
  sleep 1
done

started=$(docker logs "$API" 2>&1 | grep -o "Started LfaeApiApplication in [0-9.]* seconds" || true)
if [ -z "$started" ]; then
  echo "FAIL  the API did not start. Its log:"
  docker logs "$API" 2>&1 | tail -40
  exit 1
fi

echo "Checks:"
check "$started" "yes" "yes"

# Flyway built every table from scratch, and the first owner was created
owners=$(docker exec "$DB" psql -U lfae_admin -d lfae -tA -c "SELECT count(*) FROM users WHERE role = 'owner'")
check "first owner created from LFAE_BOOTSTRAP_OWNER_EMAIL" "1" "$owners"

# Only the Worker gets in
check "no Worker header: 403" "403" "$(status "$BASE/api/languages")"
check "wrong Worker secret: 403" "403" "$(status -H "X-LFAE-Worker-Secret: wrong" "$BASE/api/languages")"

# From here on, as the Worker would call it
worker=(-H "X-LFAE-Worker-Secret: $WORKER_SECRET" -H "X-Forwarded-Proto: https" -H "X-Forwarded-Host: lifeforall-europe.org")
check "public read (languages): 200" "200" "$(status "${worker[@]}" "$BASE/api/languages")"
check "dashboard without a session: 401" "401" "$(status "${worker[@]}" "$BASE/api/me")"

# Sign-in with Google: the request is serialized into the session (native hints)
headers=$(curl -s -o /dev/null -D - "${worker[@]}" "$BASE/api/oauth2/authorization/google" | tr -d '\r')
# Just "SESSION=<id>", sent back by hand instead of through a cookie file
session=$(echo "$headers" | grep -i '^set-cookie: SESSION=' | sed -E 's/^[Ss]et-[Cc]ookie: (SESSION=[^;]*).*/\1/')
check "Sign in with Google redirects to Google" "yes" \
  "$(echo "$headers" | grep -qi '^location: https://accounts.google.com/' && echo yes || echo no)"
check "session cookie is Secure and HttpOnly" "yes" \
  "$(echo "$headers" | grep -i '^set-cookie: SESSION=' | grep -qi 'Secure; HttpOnly' && echo yes || echo no)"
check "redirect_uri is the public site's" "yes" \
  "$(echo "$headers" | grep -q 'redirect_uri=https://lifeforall-europe.org/api/login/oauth2/code/google' && echo yes || echo no)"

# Google's answer with a wrong state: the request is read back from the session and refused
location=$(curl -s -o /dev/null -w '%{redirect_url}' -b "$session" "${worker[@]}" \
  "$BASE/api/login/oauth2/code/google?code=fake&state=wrong")
check "a forged Google answer is refused" "https://lifeforall-europe.org/dashboard/login?error=failed" "$location"

# Weekly housekeeping: called directly, with its own token instead of the Worker's
check "housekeeping without its token: 401" "401" "$(status -X POST "$BASE/api/internal/housekeeping")"
check "housekeeping with its token: 200" "200" \
  "$(status -X POST -H "Authorization: Bearer $HOUSEKEEPING_TOKEN" "$BASE/api/internal/housekeeping")"

# Native-image problems that don't break a request still show up in the log
problems=$(docker logs "$API" 2>&1 | grep -cE "ERROR|MissingReflection|MissingResource|Serializ" || true)
check "no errors in the API log" "0" "$problems"

memory=$(docker stats --no-stream --format '{{.MemUsage}}' "$API" | cut -d/ -f1)
echo "Memory in use: $memory"

if [ "$failures" -gt 0 ]; then
  echo "$failures check(s) failed. The API log:"
  docker logs "$API" 2>&1 | tail -40
  exit 1
fi
echo "All checks passed."
