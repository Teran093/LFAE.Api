#!/usr/bin/env bash
# Prepares Google Cloud for the deploy Action (.github/workflows/deploy.yml). Run it once, in Cloud
# Shell (https://shell.cloud.google.com), signed in with an account that manages the project:
#
#   PROJECT_ID=lfae-123456 bash scripts/setup-google-cloud.sh
#
# It asks for the database, Google sign-in, R2 and first owner values, so none of them is in this public
# repository. Safe to run again: what already exists is kept, secrets included.

set -euo pipefail

: "${PROJECT_ID:?Set PROJECT_ID to the project id, for example lfae-123456}"
REGION=europe-west1
REPOSITORY=lfae
SERVICE=lfae-api
# Numbers, not names: if the GitHub account or repository were deleted, someone could take its name
GITHUB_REPOSITORY_ID=1354962732

PROJECT_NUMBER=$(gcloud projects describe "$PROJECT_ID" --format='value(projectNumber)')
# Who the API runs as (reads its secrets), and who GitHub deploys as (can't read them)
RUNTIME=lfae-api@$PROJECT_ID.iam.gserviceaccount.com
DEPLOYER=github-deploy@$PROJECT_ID.iam.gserviceaccount.com
POOL=projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/github

# Every command below works on this project, whatever Cloud Shell has selected
export CLOUDSDK_CORE_PROJECT=$PROJECT_ID
# Never stop to ask: a question nobody sees would look like a script that hangs
export CLOUDSDK_CORE_DISABLE_PROMPTS=1

# exists <gcloud describe command...>
exists() {
  "$@" >/dev/null 2>&1
}

# ask <variable> <question>
ask() {
  local value=""
  while [ -z "$value" ]; do read -r -p "$2: " value; done
  printf -v "$1" '%s' "$value"
}

# save_secret <name>: saves what it reads from its input, without printing it
save_secret() {
  gcloud secrets create "$1" --replication-policy=user-managed --locations="$REGION" --data-file=- --quiet
}

# ask_secret <name> <question>: what is typed isn't shown
ask_secret() {
  if exists gcloud secrets describe "$1"; then
    echo "  $1: already saved, kept"
    return
  fi
  local value=""
  while [ -z "$value" ]; do read -r -s -p "$2 (hidden while you paste it): " value; echo; done
  printf '%s' "$value" | save_secret "$1"
}

# random_secret <name>
random_secret() {
  if exists gcloud secrets describe "$1"; then
    echo "  $1: already saved, kept"
    return
  fi
  openssl rand -base64 32 | tr -d '\r\n' | save_secret "$1"
}

echo "== APIs"
gcloud services enable run.googleapis.com artifactregistry.googleapis.com \
  secretmanager.googleapis.com iamcredentials.googleapis.com sts.googleapis.com

echo "== Accounts"
exists gcloud iam service-accounts describe "$RUNTIME" ||
  gcloud iam service-accounts create lfae-api --display-name="LFAE API (Cloud Run)"
exists gcloud iam service-accounts describe "$DEPLOYER" ||
  gcloud iam service-accounts create github-deploy --display-name="GitHub deploy Action"
# A new account takes a few seconds to be known everywhere
sleep 15

echo "== Images: only the last 3 are kept, to stay in the free 0.5 GB"
exists gcloud artifacts repositories describe "$REPOSITORY" --location="$REGION" ||
  gcloud artifacts repositories create "$REPOSITORY" --location="$REGION" --repository-format=docker
policy=$(mktemp)
trap 'rm -f "$policy"' EXIT
# When both rules match an image, the one that keeps it wins
cat >"$policy" <<'JSON'
[
  {"name": "keep-last-3", "action": {"type": "Keep"}, "mostRecentVersions": {"keepCount": 3}},
  {"name": "delete-the-rest", "action": {"type": "Delete"}, "condition": {"tagState": "any"}}
]
JSON
gcloud artifacts repositories set-cleanup-policies "$REPOSITORY" --location="$REGION" \
  --policy="$policy" --no-dry-run
gcloud artifacts repositories add-iam-policy-binding "$REPOSITORY" --location="$REGION" \
  --member="serviceAccount:$DEPLOYER" --role=roles/artifactregistry.writer >/dev/null

echo "== Secrets"
ask_secret lfae-db-password "Neon: password of lfae_api"
ask_secret lfae-google-client-secret "Google: client secret of \"LFAE production\""
ask_secret lfae-r2-access-key-id "R2: Access Key ID of the token for lfae-images"
ask_secret lfae-r2-secret-access-key "R2: Secret Access Key of the same token"
random_secret lfae-housekeeping-token
random_secret lfae-worker-secret
for secret in lfae-db-password lfae-google-client-secret lfae-housekeeping-token lfae-worker-secret \
  lfae-r2-access-key-id lfae-r2-secret-access-key; do
  gcloud secrets add-iam-policy-binding "$secret" \
    --member="serviceAccount:$RUNTIME" --role=roles/secretmanager.secretAccessor >/dev/null
done

echo "== Cloud Run service"
if exists gcloud run services describe "$SERVICE" --region="$REGION"; then
  echo "  $SERVICE: already there, kept"
else
  db_host="" google_client_id="" owner_email=""
  ask db_host "Neon: host, with \"Connection pooling\" off (ep-….aws.neon.tech)"
  # Neon's pooler shares connections between clients, which Flyway's lock doesn't support. The API
  # already has its own small pool
  if [[ $db_host == *-pooler* || $db_host == *[/@:]* ]]; then
    echo "Only the direct host is needed: no \"-pooler\", user, password or port. Run this again." >&2
    exit 1
  fi
  ask google_client_id "Google: client id of \"LFAE production\""
  ask owner_email "Google email of the first owner"
  # Google's example image holds the place until the first deploy. Settings live in the service, so
  # the Action only changes the image. Open to the internet because the Worker isn't a Google
  # account: the API itself refuses requests without the Worker's secret
  gcloud run deploy "$SERVICE" --region="$REGION" \
    --image=us-docker.pkg.dev/cloudrun/container/hello \
    --service-account="$RUNTIME" --allow-unauthenticated \
    --min-instances=0 --max-instances=2 --cpu=1 --memory=512Mi \
    --set-env-vars="^|^SPRING_PROFILES_ACTIVE=prod|DB_URL=jdbc:postgresql://$db_host/lfae|DB_USERNAME=lfae_api|GOOGLE_CLIENT_ID=$google_client_id|LFAE_BOOTSTRAP_OWNER_EMAIL=$owner_email" \
    --set-secrets="DB_PASSWORD=lfae-db-password:latest,GOOGLE_CLIENT_SECRET=lfae-google-client-secret:latest,LFAE_HOUSEKEEPING_TOKEN=lfae-housekeeping-token:latest,LFAE_WORKER_SECRET=lfae-worker-secret:latest"
fi

echo "== Photos in Cloudflare R2"
settings=$(gcloud run services describe "$SERVICE" --region="$REGION" --format=json)
if [[ $settings == *'"LFAE_R2_ENDPOINT"'* ]]; then
  echo "  already set, kept"
else
  r2_account_id="" images_url=""
  ask r2_account_id "Cloudflare: Account ID (32 letters and numbers)"
  ask images_url "Public address of the bucket lfae-images (https://…)"
  if [[ ! $r2_account_id =~ ^[0-9a-f]{32}$ || ! $images_url =~ ^https://[a-z0-9.-]+/?$ ]]; then
    echo "The Account ID or the address isn't complete. Run this again." >&2
    exit 1
  fi
  gcloud run services update "$SERVICE" --region="$REGION" \
    --update-env-vars="LFAE_R2_ENDPOINT=https://$r2_account_id.eu.r2.cloudflarestorage.com,LFAE_IMAGES_BASE_URL=${images_url%/}/" \
    --update-secrets="LFAE_R2_ACCESS_KEY_ID=lfae-r2-access-key-id:latest,LFAE_R2_SECRET_ACCESS_KEY=lfae-r2-secret-access-key:latest"
fi

gcloud run services add-iam-policy-binding "$SERVICE" --region="$REGION" \
  --member="serviceAccount:$DEPLOYER" --role=roles/run.developer >/dev/null
# Lets the deployer start the API as its own account, and as no other
gcloud iam service-accounts add-iam-policy-binding "$RUNTIME" \
  --member="serviceAccount:$DEPLOYER" --role=roles/iam.serviceAccountUser >/dev/null

echo "== GitHub signs in without a stored key, only from this repository and these branches"
exists gcloud iam workload-identity-pools describe github --location=global ||
  gcloud iam workload-identity-pools create github --location=global --display-name=GitHub
# TODO: only main once dev-api-restructure is merged (RESTRUCTURE.md, step 7, has the command)
exists gcloud iam workload-identity-pools providers describe lfae-api --location=global \
  --workload-identity-pool=github ||
  gcloud iam workload-identity-pools providers create-oidc lfae-api --location=global \
    --workload-identity-pool=github \
    --issuer-uri=https://token.actions.githubusercontent.com/ \
    --attribute-mapping="google.subject=assertion.sub,attribute.repository_id=assertion.repository_id,attribute.ref=assertion.ref" \
    --attribute-condition="assertion.repository_id == '$GITHUB_REPOSITORY_ID' && assertion.ref in ['refs/heads/main', 'refs/heads/dev-api-restructure']"
gcloud iam service-accounts add-iam-policy-binding "$DEPLOYER" \
  --role=roles/iam.workloadIdentityUser \
  --member="principalSet://iam.googleapis.com/$POOL/attribute.repository_id/$GITHUB_REPOSITORY_ID" >/dev/null

echo
echo "Done. In GitHub: LFAE.Api → Settings → Secrets and variables → Actions → Variables, add"
echo "  GCP_PROJECT_ID      $PROJECT_ID"
echo "  GCP_PROJECT_NUMBER  $PROJECT_NUMBER"
echo "The service's address (for the Worker's API_ORIGIN; Google's redirect URI uses the website's address):"
gcloud run services describe "$SERVICE" --region="$REGION" --format='value(status.url)'
