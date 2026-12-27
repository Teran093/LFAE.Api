#!/usr/bin/env bash
# Prepares what the weekly Action (.github/workflows/weekly.yml) needs. Run it once, in Cloud Shell
# (https://shell.cloud.google.com), after scripts/setup-google-cloud.sh and the first deploy:
#
#   PROJECT_ID=lfae-123456 bash scripts/setup-weekly-jobs.sh
#
# It creates the database user lfae_backup, which can only read, and shows the two values to save as
# secrets in GitHub. Running it again gives that user a new password: save it in GitHub again.

set -euo pipefail

: "${PROJECT_ID:?Set PROJECT_ID to the project id, for example lfae-123456}"
REGION=europe-west1
export CLOUDSDK_CORE_PROJECT=$PROJECT_ID
export CLOUDSDK_CORE_DISABLE_PROMPTS=1

# The API's own settings say where the database is, so nobody has to paste it again
db_url=$(gcloud run services describe lfae-api --region="$REGION" --format=json |
  jq -r '.spec.template.spec.containers[0].env[] | select(.name == "DB_URL") | .value')
# jdbc:postgresql://<host>/<database> → <host>/<database>
address=${db_url#jdbc:postgresql://}
if [ -z "$address" ] || [ "$address" = "$db_url" ]; then
  echo "The lfae-api service has no DB_URL: run scripts/setup-google-cloud.sh first." >&2
  exit 1
fi

password=$(openssl rand -hex 24)
PGPASSWORD=$(gcloud secrets versions access latest --secret=lfae-db-password)
export PGPASSWORD PGCONNECT_TIMEOUT=30

echo "== A database user that can only read"
# As lfae_api, the owner of the tables: the last line also covers the tables future versions create
psql --quiet --no-psqlrc -v ON_ERROR_STOP=1 -v password="$password" \
  "postgresql://lfae_api@$address?sslmode=${PGSSLMODE:-require}" <<'SQL'
SELECT 'CREATE ROLE lfae_backup'
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'lfae_backup') \gexec
ALTER ROLE lfae_backup WITH LOGIN PASSWORD :'password';
GRANT USAGE ON SCHEMA public TO lfae_backup;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO lfae_backup;
GRANT SELECT ON ALL SEQUENCES IN SCHEMA public TO lfae_backup;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO lfae_backup;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON SEQUENCES TO lfae_backup;
SQL

echo
echo "Done. In GitHub: LFAE.Api → Settings → Secrets and variables → Actions → Secrets, add these two."
echo "Copy them straight there, and close this window afterwards: they are passwords."
echo
echo "  BACKUP_DATABASE_URL"
echo "postgresql://lfae_backup:$password@$address?sslmode=${PGSSLMODE:-require}"
echo
echo "  LFAE_HOUSEKEEPING_TOKEN"
gcloud secrets versions access latest --secret=lfae-housekeeping-token
echo
