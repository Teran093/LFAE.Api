#!/usr/bin/env bash
# Builds the native image and checks it starts and answers like production would, before a deploy.
# Uses its own throwaway PostgreSQL (never lfae-db), an S3 server that plays Cloudflare R2 and made-up
# secrets, and removes everything at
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
R2=lfae-smoke-r2
PORT=8090
BASE=http://localhost:$PORT
OWNER_EMAIL=owner@example.com

# Made up for this run only: nothing real ever reaches the containers
DB_PASSWORD=$(openssl rand -hex 16)
WORKER_SECRET=$(openssl rand -hex 24)
HOUSEKEEPING_TOKEN=$(openssl rand -hex 24)
R2_KEY_ID=$(openssl rand -hex 16)
R2_SECRET=$(openssl rand -hex 24)

failures=0

cleanup() {
  docker rm -f "$API" "$DB" "$R2" >/dev/null 2>&1 || true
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

echo "Starting an S3 server in place of R2..."
docker run -d --name "$R2" --network "$NETWORK" --entrypoint sh rclone/rclone:1 -c \
  "mkdir -p /files && exec rclone serve s3 --addr :9000 --auth-key '$R2_KEY_ID,$R2_SECRET' --dir-cache-time 0 /files" >/dev/null
# Files the housekeeping has to tell apart: a church's photo, one of a church in the trash, one left
# without a row long ago, and one just saved, as if its upload hadn't finished
docker exec "$R2" sh -c 'mkdir -p /files/lfae-images/churches && cd /files/lfae-images/churches &&
  touch smoke-cover.webp smoke-trashed.webp smoke-orphan.webp smoke-uploading.webp && touch -d "2026-01-01 00:00:00" smoke-orphan.webp'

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
  -e LFAE_IMAGES_BASE_URL=https://images.example.com/ \
  -e LFAE_R2_ENDPOINT="http://$R2:9000" \
  -e LFAE_R2_ACCESS_KEY_ID="$R2_KEY_ID" \
  -e LFAE_R2_SECRET_ACCESS_KEY="$R2_SECRET" \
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
  docker logs "$API" 2>&1 | grep -vE "^\s+at " | tail -60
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

# From here on, as the Worker would call it, plus the Forwarded header Cloud Run adds by itself
worker=(-H "X-LFAE-Worker-Secret: $WORKER_SECRET" -H "X-Forwarded-Proto: https" -H "X-Forwarded-Host: lifeforall-europe.org"
  -H 'Forwarded: for="203.0.113.7";proto=https')
check "public read (languages): 200" "200" "$(status "${worker[@]}" "$BASE/api/languages")"
check "dashboard without a session: 401" "401" "$(status "${worker[@]}" "$BASE/api/me")"

# Countries in a language other than the image's default locale: the names come from the database,
# and the Collator must still sort them (native images carry only the default locale's data)
docker exec "$DB" psql -q -v ON_ERROR_STOP=1 -U lfae_admin -d lfae \
  -c "UPDATE languages SET active = true WHERE code = 'es'" >/dev/null
countries=$(curl -s "${worker[@]}" "$BASE/api/countries?lang=es")
check "countries in Spanish, sorted by name" '"Alemania","España","Francia","Italia","Portugal","Reino Unido"' \
  "$(echo "$countries" | grep -o '"name":"[^"]*"' | sed 's/"name"://' | paste -sd, -)"
check "countries: code and name as JSON" "yes" \
  "$(echo "$countries" | grep -q '{"code":"DE","name":"Alemania"}' && echo yes || echo no)"
check "dashboard countries without a session: 401" "401" "$(status "${worker[@]}" "$BASE/api/dashboard/countries/available")"

# Churches with data: the first public reads of lazy relations (translations, meetings, photos) and
# the records and enums Jackson writes. No uploads: they need someone signed in.
# One church on the website, and one 91 days in the trash, with a photo, for the housekeeping below.
docker exec -i "$DB" psql -q -v ON_ERROR_STOP=1 -U lfae_admin -d lfae >/dev/null <<'SQL'
INSERT INTO meeting_types (id) VALUES ('00000000-0000-0000-0000-000000000001');
INSERT INTO meeting_type_translations (meeting_type_id, language_code, name)
VALUES ('00000000-0000-0000-0000-000000000001', 'en', 'Sunday service');

INSERT INTO churches (id, type, slug, country_code, city, address, latitude, longitude, created_at, updated_at)
VALUES ('00000000-0000-0000-0000-000000000010', 'church', 'lisboa', 'PT', 'Lisboa', 'Rua Example 1',
        38.722252, -9.139337, now(), now());
INSERT INTO church_translations (church_id, language_code, name, city, description)
VALUES ('00000000-0000-0000-0000-000000000010', 'en', 'Church in Lisbon', 'Lisbon', E'First paragraph.\n\nSecond paragraph.');
INSERT INTO church_meetings (church_id, meeting_type_id, weekday, start_time)
VALUES ('00000000-0000-0000-0000-000000000010', '00000000-0000-0000-0000-000000000001', 7, '11:00');
INSERT INTO images (id, storage_key, content_type, width, height, size_bytes, created_at)
VALUES ('00000000-0000-0000-0000-000000000020', 'churches/smoke-cover.webp', 'image/webp', 1920, 1080, 200000, now()),
       ('00000000-0000-0000-0000-000000000021', 'churches/smoke-gallery.webp', 'image/webp', 1200, 800, 100000, now());
INSERT INTO image_translations (image_id, language_code, alt_text, caption)
VALUES ('00000000-0000-0000-0000-000000000020', 'en', 'The church hall', NULL),
       ('00000000-0000-0000-0000-000000000021', 'en', 'People singing', 'Sunday service');
INSERT INTO church_images (image_id, church_id, kind, position)
VALUES ('00000000-0000-0000-0000-000000000020', '00000000-0000-0000-0000-000000000010', 'cover', NULL),
       ('00000000-0000-0000-0000-000000000021', '00000000-0000-0000-0000-000000000010', 'gallery', 0);

INSERT INTO churches (id, type, slug, country_code, city, created_at, updated_at, deleted_at, deleted_by)
SELECT '00000000-0000-0000-0000-000000000011', 'mission_center', 'porto', 'PT', 'Porto',
       now() - interval '100 days', now() - interval '100 days', now() - interval '91 days', id
FROM users WHERE role = 'owner';
INSERT INTO church_translations (church_id, language_code, name)
VALUES ('00000000-0000-0000-0000-000000000011', 'en', 'Mission centre in Porto');
INSERT INTO images (id, storage_key, content_type, width, height, size_bytes, created_at)
VALUES ('00000000-0000-0000-0000-000000000022', 'churches/smoke-trashed.webp', 'image/webp', 1200, 800, 100000, now());
INSERT INTO image_translations (image_id, language_code, alt_text)
VALUES ('00000000-0000-0000-0000-000000000022', 'en', 'A street in Porto');
INSERT INTO church_images (image_id, church_id, kind, position)
VALUES ('00000000-0000-0000-0000-000000000022', '00000000-0000-0000-0000-000000000011', 'gallery', 0);

-- An event to come in Lisbon; a past one in Porto, which keeps its place when that church is deleted for
-- good; and one 91 days in the trash
INSERT INTO events (id, slug, published, start_date, start_time, church_id, registration, created_at, updated_at)
VALUES ('00000000-0000-0000-0000-000000000030', 'conference', true, current_date + 30, '20:00',
        '00000000-0000-0000-0000-000000000010', 'coming_soon', now(), now()),
       ('00000000-0000-0000-0000-000000000031', 'past-event', true, current_date - 120, NULL,
        '00000000-0000-0000-0000-000000000011', 'not_needed', now(), now());
INSERT INTO event_translations (event_id, language_code, title, description)
VALUES ('00000000-0000-0000-0000-000000000030', 'en', 'Conference', E'First day.\n\nSecond day.');
INSERT INTO events (id, slug, start_date, city, country_code, registration, created_at, updated_at, deleted_at, deleted_by)
SELECT '00000000-0000-0000-0000-000000000032', 'trashed-event', current_date + 60, 'Madrid', 'ES', 'coming_soon',
       now() - interval '100 days', now() - interval '100 days', now() - interval '91 days', id
FROM users WHERE role = 'owner';
SQL

churches=$(curl -s "${worker[@]}" "$BASE/api/churches?lang=en")
check "church list: only the church outside the trash" "1" "$(echo "$churches" | grep -o '"slug":"[a-z-]*"' | wc -l | tr -d ' ')"
check "church list: type, meeting and cover as JSON" "yes" \
  "$(echo "$churches" | grep -q '"type":"church"' && echo "$churches" | grep -q '"Sunday service"' \
    && echo "$churches" | grep -q '"url":"https://images.example.com/churches/smoke-cover.webp"' && echo yes || echo no)"
church=$(curl -s "${worker[@]}" "$BASE/api/churches/lisboa?lang=en")
check "church page: description, gallery and caption" "yes" \
  "$(echo "$church" | grep -q '"Second paragraph."' && echo "$church" | grep -q '"caption":"Sunday service"' \
    && echo yes || echo no)"
check "church in the trash: 404" "404" "$(status "${worker[@]}" "$BASE/api/churches/porto")"
events=$(curl -s "${worker[@]}" "$BASE/api/events?lang=en")
check "event list: only the published one to come, at its church" "yes" \
  "$(echo "$events" | grep -q '"startTime":"20:00"' && echo "$events" | grep -q '"Church in Lisbon"' \
    && [ "$(echo "$events" | grep -o '"title"' | wc -l | tr -d ' ')" = "1" ] && echo yes || echo no)"
check "event page: its description" "yes" \
  "$(curl -s "${worker[@]}" "$BASE/api/events/conference?lang=en" | grep -q '"Second day."' && echo yes || echo no)"
# Photos come from R2's own address: the API serves no folder in production
check "no /images/ folder in production: 404" "404" "$(status "${worker[@]}" "$BASE/images/churches/smoke-cover.webp")"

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
# The gallery photo has a row but no file in storage: it is counted
housekeeping=$(curl -s -X POST -H "Authorization: Bearer $HOUSEKEEPING_TOKEN" "$BASE/api/internal/housekeeping")
check "housekeeping with its token: its counts" \
  '"eventsPurged":1,"churchesPurged":1,"consentsDeleted":0,"orphanFilesDeleted":1,"photosWithoutFile":1' \
  "$(echo "$housekeeping" | grep -o '"eventsPurged".*[0-9]')"
files=$(docker exec "$R2" sh -c "ls /files/lfae-images/churches" | sort | paste -sd, -)
check "only the used and the new files are left in storage" "smoke-cover.webp,smoke-uploading.webp" "$files"
# The church 91 days in the trash is gone, its photo's row too
purged=$(docker exec "$DB" psql -U lfae_admin -d lfae -tA -c \
  "SELECT (SELECT count(*) FROM churches WHERE slug = 'porto') + (SELECT count(*) FROM images WHERE storage_key = 'churches/smoke-trashed.webp')")
check "housekeeping purged the old church and its photo" "0" "$purged"

place=$(docker exec "$DB" psql -U lfae_admin -d lfae -tA -c \
  "SELECT church_id IS NULL, venue, city, country_code FROM events WHERE slug = 'past-event'")
check "the past event kept its church's place" "t|Mission centre in Porto|Porto|PT" "$place"

# Native-image problems that don't break a request still show up in the log
problems=$(docker logs "$API" 2>&1 | grep -cE "ERROR|MissingReflection|MissingResource|Serializ" || true)
check "no errors in the API log" "0" "$problems"

memory=$(docker stats --no-stream --format '{{.MemUsage}}' "$API" | cut -d/ -f1)
echo "Memory in use: $memory"

if [ "$failures" -gt 0 ]; then
  echo "$failures check(s) failed. The API log:"
  docker logs "$API" 2>&1 | grep -vE "^\s+at " | tail -60
  exit 1
fi
echo "All checks passed."
