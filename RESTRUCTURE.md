# Restructure notes (`dev-api-restructure`)

> **Temporary file: delete it before merging this branch into `main`.**
>
> It holds every decision of the restructure, so the work can continue from any machine or
> session. Record new decisions here as they are taken.

## Where we left off (2026-12-25)

- **Churches and countries are merged into `dev-api-restructure`** (2026-12-25): LFAE.Api #4
  (churches, contacts, meetings, trash, images), #5 (countries, and the activity log saying what
  changed in a language, migration `V4_5`; 551 tests pass) and #6. #5 was merged into `dev-churches`
  after #4, so #6 brought its commits here. Each part's pieces: [Part 4](#part-4-in-pieces),
  [Part 5](#part-5-in-pieces), [Part 6](#part-6-in-pieces), [Part 7](#part-7-in-pieces),
  [Part 8](#part-8-in-pieces), [Part 9](#part-9-in-pieces).
- **Also merged on 2026-12-25:** LFAE.Client #10 (languages and countries) and LFAE.Docs #3 (how
  photos are stored), #4 (mobile) and #5 (languages and countries guide). No PRs are open.
- **The languages page was redesigned on the way** (Isaac, 2026-12-25): a list with switches, and
  **no "add language"**, as a new one also needs the website's texts translated.
- **Still to do for those parts:** Isaac tests languages, countries and the activity log against the
  real API (Claude only checked them against a mocked one; restarting the API applies `V4_5`), and
  `scripts/smoke-native.sh` runs again before deploying (last run before the activity log change).
- **When this branch reaches `main`:** LFAE.Docs' `developers/how-photos-are-stored.md` names
  `dev-api-restructure` twice (a link to `docs/images.md` and a mention): change both to `main`.
- **Now: the client's churches**, on `dev-dashboard-churches` in LFAE.Client (from `main`), pieces
  C.1–C.11 of [Client adaptation](#client-adaptation). All of them are done; next, phase B.
- **Reuse `utils/` before writing a helper** (Isaac, 2026-12-16): read every file in `utils/` (API)
  and `src/app/shared/utils/` (client) when adding a feature, and use what is there. A helper two
  classes need goes there; moving private copies of one is a refactor in **its own commit** (as
  `154b99d` did for `Texts.trimToNull`). Written in both repos' `CLAUDE.md`; the client's rule is
  on its branch `dev-reuse-utils` (commit `dd594d6`, not merged yet).
- **The deployment accounts are set up** (2026-12-16) except moving the DNS to Cloudflare, deferred
  on purpose (deadline: the Hostinger renewal, 2027-04-04). What is done and what waits for the DNS
  is in the guide linked below.
- **How we work on it** (Isaac, 2026-12-14): Claude writes every piece, explains it in Spanish and
  waits for Isaac's review before committing and moving on. Isaac may take over any piece.
- **Only English is active** in both local databases (`lfae` and `lfae_test`), so the API answers
  everything in English until an owner turns another language on. Tests that need Spanish turn it on
  inside their own transaction.
- **The local `lfae` database is at `4.3`** (applied 2026-12-17).
- **Isaac sets up the accounts himself** (2026-12-15): João gave him access to the ministry's Gmail
  (`conferenciaseuropeias@gmail.com`), which only creates each service and grants Isaac's personal
  account access; everything else is done with his own account. Step-by-step guide (Spanish, a
  Claude Doc): https://claude.ai/artifact/9y18ozmGR7deKVi7xonozg. One correction to the earlier plan:
  Google asks for the card when the billing account is created, so the ministry's account creates it
  with Isaac's card, then adds Isaac's personal account as Billing Account Administrator.

Earlier the same day (evening):

- **`dev-users` is merged into `dev-api-restructure`**
  ([LFAE.Api#2](https://github.com/Teran093/LFAE.Api/pull/2), 2026-12-12). The client uses it:
  sign-in page ([LFAE.Client#7](https://github.com/Teran093/LFAE.Client/pull/7)) and dashboard
  shell ([#8](https://github.com/Teran093/LFAE.Client/pull/8)), both merged into the client's
  `main`, which already has `"xfwd": true` in `proxy.conf.json`.
- **Also merged on 2026-12-14:**
  - [LFAE.Client#9](https://github.com/Teran093/LFAE.Client/pull/9) (`dev-dashboard-users`): the
    Users and Activity pages, toasts and the Google sign-in button. Its dense code was rewritten
    step by step (named variables, plain `if`s, small helpers) so Isaac can read it.
  - [LFAE.Docs#1](https://github.com/Teran093/LFAE.Docs/pull/1) (`dev-users`): the two sign-in
    pages for developers.
  - [LFAE.Docs#2](https://github.com/Teran093/LFAE.Docs/pull/2) (`dev-dashboard-users`): the
    dashboard guide for Users and Activity, with annotated screenshots taken by
    `pnpm screenshots` (example data, no API needed).
- **Users are on `main` in LFAE.Client and LFAE.Docs, not in LFAE.Api.** The API's `main` still
  has the code from before the restructure; everything comes over in the final PR of
  `dev-api-restructure` (see [Branches](#branches)). Until then, don't deploy the API from `main`:
  the dashboard couldn't sign in.
- **Phase A of the deployment is merged** ([LFAE.Api#3](https://github.com/Teran093/LFAE.Api/pull/3),
  2026-12-14): the native image works, sign-in included. João has the accounts checklist (a shared
  doc Isaac sent him).
- **Still open:**
  - Isaac's questions about the Google Cloud setup (see
    [The dev OAuth client](#the-dev-oauth-client-in-google-cloud-created-2026-12-03)) and the notes
    in [To tell João](#to-tell-joão).
  - The checklist in [Before merging](#before-merging).
  - The client's own list (pages to review, João's tasks, dark mode): `LFAE.Client/PENDING.md`.
- **Isaac's machine is ready** (checked 2026-12-14): `.env` has every key (housekeeping token
  included), `lfae_test` exists, Docker's `lfae-db` is healthy. The local `lfae` database is at
  `3.2`: the next `spring-boot:run` applies `V3_3`.
- **To resume on another machine:**
  1. `git fetch`; `git switch dev-api-restructure` in LFAE.Api and `dev-dashboard-churches`
     in LFAE.Client (once it's pushed); `docker compose up -d` in LFAE.Api.
  2. `.env` in LFAE.Api (git-ignored, never committed): `DB_PASSWORD`, `GOOGLE_CLIENT_ID`,
     `GOOGLE_CLIENT_SECRET` (the last two from Isaac's password manager) and
     `LFAE_BOOTSTRAP_OWNER_EMAIL` (your own Google email). Optional: `LFAE_HOUSEKEEPING_TOKEN`
     (`openssl rand -base64 32`) to call the housekeeping endpoint. Check keys only, never print the values.
  3. **The tests' database, once per machine** (since part 8.1; a brand-new Docker volume creates
     it by itself, an older one doesn't). Without it `./mvnw test` fails to connect:
     `docker exec lfae-db psql -U lfae_admin -d lfae -c "CREATE DATABASE lfae_test OWNER lfae_admin"`
  4. On a fresh database, the first `spring-boot:run` creates you as owner from
     `LFAE_BOOTSTRAP_OWNER_EMAIL`: no `INSERT` by hand. (Tests no longer do it: they use
     `lfae_test`, with no bootstrap owner.)
  5. `./mvnw spring-boot:run`, then `pnpm start` in LFAE.Client, then open
     `http://localhost:4200/api/oauth2/authorization/google` (must end on `localhost:4200/dashboard`).

Earlier (2026-12-10):

- `dev-users` finished (steps 1–9): login with Google, sessions, the first owner, every endpoint,
  the weekly housekeeping endpoint and 180 tests on their own `lfae_test` database. The tests found
  one real gap, fixed by `V3_3` (part 8.5). See [Step 9, done](#step-9-done-2026-12-10).
- Isaac wrote the simpler parts himself (6.1, 6.2, half of 6.3 and 6.4's request DTO).

Earlier (2026-12-02):

- Nothing of the churches module has been written yet: no branch, no migration, no code.
- All proposals were confirmed on 2026-12-02. The module order changed: users first.
- The users and login design was decided on 2026-12-02 (see [Users and roles](#users-and-roles)).
- João answered the deck on 2026-12-02: no budget, no time to maintain a server, fewer roles. The
  roles, the images and the deployment were changed to fit (see [Deployment](#deployment)). The
  new plan was approved on 2026-12-02.
- **`dev-users` is in progress** (see [`dev-users` progress](#dev-users-progress)): Isaac builds it
  step by step with Claude, to learn. The deployment comes after it, in `dev-deploy` (see
  [Branches](#branches)).
- The schema comes from the decisions below. The client's current church model
  (`LFAE.Client/src/app/core/models/church.ts`, static data in `core/services/church.service.ts`)
  was used as a reference for the fields; it is temporary and is not the target shape.

## `dev-deploy` progress

Planned on 2026-12-14. Same pace as `dev-users`: Isaac builds each part with Claude (explain,
propose, apply, check, commit), one part at a time, pausing before the next. The full checklist,
manual steps included, is in [Deployment steps](#deployment-steps); this section orders the code.

**Why in two phases (decided 2026-12-14).** Half of the deployment waits on accounts, a card and
João (steps 1–3 of [Deployment steps](#deployment-steps)). The riskiest part doesn't: whether the
API works as a GraalVM native image, with Spring Security, the Google login and sessions stored in
the database. So:

- **Phase A, branch `dev-deploy`, local only:** the native image built and checked on Isaac's
  machine, plus the production configuration. Merged into `dev-api-restructure` when it works, so
  `dev-churches` is built on top of it.
- **Meanwhile (João):** steps 1–3 of [Deployment steps](#deployment-steps): the ministry Google
  account, Google Cloud with its budget alert, Neon, Cloudflare and the production OAuth client.
  They're needed before 2027-04-04 anyway (Hostinger's renewal).
- **Then `dev-churches`** (`V4`). Every module from here on must keep the native build working:
  check it before its PR (part A.6), until the deploy Action checks it by itself.
- **Phase B, branch `dev-deploy-cloud`, once the accounts exist:** the deploy Action, the first
  deploy, the weekly Actions and the client's Worker.

### Phase A: the native image, locally (`dev-deploy`)

No account needed: Docker (14 GB and 16 CPUs on Isaac's machine; the native build needs about
8 GB) and the local `lfae-db`. GraalVM runs inside a container, so nothing is installed on Windows.

| Part | What                                                                                                                                         | What for                                                                                                                    | State            |
| ---- | -------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------- | ---------------- |
| A.1  | AOT on the normal JVM: `native-maven-plugin` in the `native` profile, `process-aot`, then start the API with `-Dspring.aot.enabled=true`     | Spring's AOT step finds most native problems in seconds, before an 8-minute native build. GraalVM's Java 25 support: in A.2 | Done (`4f71011`) |
| A.2  | `Dockerfile` in two stages (GraalVM builds the binary; a small image runs it) and `.dockerignore`                                            | The same build locally and in the deploy Action, with no GraalVM on anyone's machine                                        | Done (`8bb3e62`) |
| A.3  | Run the native image against `lfae-db` with `.env`: startup time, memory, public endpoints, Flyway, the first owner                          | Know it starts and talks to PostgreSQL; the numbers choose Cloud Run's memory (e.g. 512 MiB)                                | Done (`021e67b`) |
| A.4  | Sign-in and sessions on the native image: the hints Java serialization needs (`LfaeUser`, the `SecurityContext`, Google's login request)     | Spring Session JDBC stores the session serialized: without hints nobody can sign in. Test login, `/api/me`, logout, revoke  | Done (`5e96283`) |
| A.5  | Production configuration: an `application-prod.properties` profile (database from the environment, `PORT`, secure cookie, no SQL in the log) | Everything Cloud Run needs is read from the environment, and the local setup doesn't change                                 | Done (`27c72cd`) |
| A.6  | A script or command to build and smoke-check the native image, and a note in `CLAUDE.md`                                                     | Each module's PR checks the native build until the deploy Action does it                                                    | Done (`f979bc4`) |
| A.7  | Check the decisions below still hold, then the PR into `dev-api-restructure`                                                                 | Phase A closed: native image proven (or the fallback chosen)                                                                | Done (PR #3)     |

Decisions for phase A (explained to Isaac on 2026-12-14 in a private report page):

- **If native fails, the normal JVM** (Isaac, 2026-12-14): Cloud Run with startup CPU boost (a few
  seconds on the first request after a pause, only felt in the dashboard). A.2's Dockerfile then
  builds a JVM image instead; record the reason here. The switch is a developer's decision, never
  automatic: native problems show up when building or in the smoke check (A.6 locally, later the
  deploy Action, which stops before deploying and leaves the running version in place; GitHub
  emails whoever started it). A gap the smoke check misses shows as a 500 in Cloud Run's logs: phase
  B adds an alert by email (Error Reporting or a log-based alert) so it isn't missed. Give it a few
  days of work before falling back.
- **Only the Worker reaches Cloud Run** (Isaac, 2026-12-14): the Worker adds a header with a shared
  secret, and an API filter answers 403 to any request without it, except
  `POST /api/internal/housekeeping` (the weekly Action calls Cloud Run directly with its own token).
  It protects Neon's free hours from bots calling the `run.app` address and makes the
  `X-Forwarded-*` headers trustworthy. Written in A.5; the secret is set in phase B.
- **Secrets in Secret Manager** (Isaac, 2026-12-14), handed to the API by Cloud Run as environment
  variables, so the code reads them as today. Six in all: Neon's password, the production
  `GOOGLE_CLIENT_SECRET`, `LFAE_HOUSEKEEPING_TOKEN` and the Worker's header secret (phase B), plus
  R2's two keys (churches). Not secret, so plain variables: the Google client id, Neon's URL and
  user. The free plan covers 6 _active versions_: when rotating a secret, destroy the old version
  (a disabled one still counts). Each extra version costs cents a month; check the price in phase B
  and note the rotation step in the "what to do if…" guide. Single region (`europe-west1`).

What A.2 measured (2026-12-14, on Isaac's machine): GraalVM CE 25.0.2 builds Java 25 without
trouble; the native build takes about 4 minutes and peaks at **9.8 GB of RAM**; the binary is 190 MB
and the image 293 MB. The builder has glibc 2.39, so the runtime must be Debian 13 (2.41): Debian 12
(2.36) would not start it. In B.1, check the Action runner's memory: if it has less than ~10 GB,
cap native-image's heap (for example `-J-Xmx6g` in the plugin's `buildArgs`) and accept a slower
build.

What A.3 measured (2026-12-14, native image in Docker against `lfae-db`): it starts in **0.34 s**
(about 6 s on the normal JVM) and uses **about 100 MiB** of memory, so Cloud Run's smallest size
(256 MiB to 512 MiB) is enough; choose in B.2. Flyway validates the 6 migrations; public endpoints
and the 401s answer as on the JVM. Two hints were needed, in `config/NativeHints.java`. Sign-in
with Google answers **500**: the session can't serialize `OAuth2AuthorizationRequest`
(`SerializationConstructorAccessor class not found`). That is A.4's starting point. To repeat the
run (port 8082, as Isaac's 8080 may be busy):

```bash
docker build -t lfae-api:a2 .
docker run --rm --name lfae-api-a3 --network lfaeapi_default --env-file .env \
  -e "SPRING_DATASOURCE_URL=jdbc:postgresql://lfae-db:5432/lfae?logServerErrorDetail=false" \
  -p 8082:8080 lfae-api:a2
```

What A.4 proved (2026-12-14): Isaac signed in with Google, browsed Users and Activity, reloaded and
signed out against the native image (LFAE.Client on 4200 with a proxy to the container on 8082);
`activity_log` recorded the login and logout and the log showed no errors. The session needed
serialization hints for 20 classes; **`NativeHintsTest` lists any class a sign-in writes that
`NativeHints` lacks**, so a future change to what the session holds fails in seconds on the JVM.
Flyway logs `Unable to scan location: /db/migration (unsupported protocol: resource)` four times at
startup: harmless, as Spring Boot gives Flyway a scanner that works in native images (it validates
all 6 migrations; a missing one would stop the start).

What A.5 left ready (2026-12-14, tried on the JVM with the `prod` profile): Cloud Run needs
`SPRING_PROFILES_ACTIVE=prod`, `DB_URL` (`jdbc:postgresql://<host>/<database>`), `DB_USERNAME`,
`GOOGLE_CLIENT_ID`, and from Secret Manager `DB_PASSWORD`, `GOOGLE_CLIENT_SECRET`,
`LFAE_HOUSEKEEPING_TOKEN` and `LFAE_WORKER_SECRET`; `PORT` comes from Cloud Run, and
`LFAE_BOOTSTRAP_OWNER_EMAIL` only for the first start. A missing required one stops the start and
names it. Without `X-LFAE-Worker-Secret` every request gets a 403 before reaching the session or
the database; housekeeping passes to its own token check. The session and `XSRF-TOKEN` cookies are
`Secure`, and Google's `redirect_uri` follows the Worker's `X-Forwarded-*` headers. **For B.4, the
Worker must overwrite** (never pass on) `X-LFAE-Worker-Secret`, `X-Forwarded-Host` and
`X-Forwarded-Proto` with its own values, so a visitor can't send their own.

What A.6 left ready (2026-12-14): `scripts/smoke-native.sh` builds the image and runs 13 checks
against a throwaway PostgreSQL (Flyway from scratch, the first owner, the Worker's 403, Google's
sign-in through the session, housekeeping, a clean log); `--no-build` re-checks the last image. It
was proven to fail on a broken image. B.1's deploy Action runs it before deploying. It also found
that a database Flyway can't reach showed a `NoSuchMethodException` instead of the real cause; a
hint fixed it.

### Phase B: the cloud (`dev-deploy-cloud`, after `dev-churches`)

Needs steps 1–3 of [Deployment steps](#deployment-steps) done. Parts outlined now, detailed when
phase B starts:

| Part | What                                                                                                             | State   |
| ---- | ---------------------------------------------------------------------------------------------------------------- | ------- |
| B.1  | Artifact Registry (keeping 3 images), Workload Identity Federation, and the deploy Action started by hand        | Done    |
| B.2  | First deploy to Cloud Run with Neon; sign in as Isaac, make João an owner (step 6 of the deployment steps)       | Done    |
| B.3  | Weekly Actions: housekeeping and `pg_dump` into R2; restore one copy locally to prove the backup                 | Done    |
| B.4  | LFAE.Client, its own branch: the Worker forwards `/api/**`, KV cache, production `API_BASE_URL` (step 5)         | Done    |
| B.5  | The "what to do if…" guide, `CLAUDE.md`, and a deployment page in `LFAE.Docs` (it says the setup is provisional) | Partly  |
| B.6  | Photos in R2: an `ImageStorage` for it (`lfae.images.storage=r2`) and the weekly sweep of orphan files           | Done    |

**B.1, how it works** (2026-12-26): `scripts/setup-google-cloud.sh` is run once by Isaac in Cloud Shell. It
creates the image repository, two accounts (the API's, which reads its secrets, and GitHub's, which only
pushes images and changes the service), the four secrets, the Cloud Run service with its settings, and
the keyless sign-in for GitHub. `.github/workflows/deploy.yml` tests, builds, checks and only changes
the service's image, so no setting or email is in this public repository. Two things to know:

- **GitHub only shows "Run workflow" (and runs weekly schedules) for files on the default branch**,
  and `main` has the code from before the restructure. So `dev-api-restructure` is the default
  branch until the final PR (Isaac, 2026-12-26).
- Google only accepts deploys from `main` and `dev-api-restructure`. After the final PR,
  only `main` (step 7 of the [Deployment steps](#deployment-steps)).

**Where phase B is** (2026-12-26):

- **B.2 and B.4:** done. Isaac signed in to the published dashboard. Left: make João an owner. The first
  sign-in failed because Cloud Run adds a `Forwarded` header without a host, which made Spring ignore the
  Worker's `X-Forwarded-Host`: `ForwardedHeadersConfig` fixes it (PR #10).
- **B.3:** written and rehearsed against a throwaway PostgreSQL and S3 server (branch `dev-weekly-jobs`). The
  R2 token and GitHub's five secrets are in place. The first real run worked, and Isaac restored that copy
  locally (2026-12-27).
- **B.5:** five pages in LFAE.Docs: how it works, the cache, how to do things, the weekly jobs and the "what to
  do if…" guide. Left: local testing, the Neon `dev` branch, and what B.6 adds.

- **B.6:** done (2026-12-28): deployed, and Isaac uploaded real photos.

**B.6, decisions** (2026-12-27):

- Amazon's S3 client, as Cloudflare recommends for Java, not requests signed by hand.
- The photos' public address is a Cloud Run variable (`LFAE_IMAGES_BASE_URL`): `images.lifeforall-europe.org`
  needs the domain in Cloudflare (step 7), so until then it is the bucket's `r2.dev` address.
- `lfae.images.storage=none` is gone: with R2, a `503` now means R2 didn't take the file.
- The sweep deletes nothing if it finds more than 50 orphans: photos have no backup.
- Cloudflare keeps its copy of a photo for a day, not a year, so a deleted one stops being served.

**B.3, decisions** (2026-12-27):

- One Action (`weekly.yml`), two jobs: the backup, then the housekeeping, which runs even if the backup fails.
- Each copy is restored into a throwaway PostgreSQL before it is saved. Without the sessions' rows: whoever got
  the file could use them to sign in.
- The Action reads the database as `lfae_backup`, which can only read (`scripts/setup-weekly-jobs.sh`).
- Never a GitHub artifact, and no address or row in the log: the repository is public.
- R2 has no write-only permission, so the token is "Object Read & Write", only for `lfae-backups`.
- Google answers 411 to a `POST` without a body length: `curl` needs `--data ''`.

**The orphan sweep (B.6)**, agreed with Isaac on 2026-12-24: part of the weekly housekeeping.
`ImageStorage` gets a `list()`; files with no `images.storage_key` row and **older than one day** are
deleted (an upload in progress saves its file before the commit). Rows whose file is missing are
only counted and logged, never deleted: the photo can't be recreated, and an editor replaces it from
the dashboard. Orphan files come from a failed delete after a commit (logged by `ImageFiles`) or a
commit whose outcome is unknown (the file is kept on purpose). Left for phase B because production has
no files before R2, and R2's listing differs from the local folder's.

Also for phase B, agreed with Isaac on 2026-12-14 (instead of an in-app environment switcher, which
would clash with the same-origin cookie and CSRF and put hidden code on the public site):

- **A Neon `dev` branch** for testing with a copy of real data, or sharing data with João: each
  points the database URL in their `.env` at it. Give it its own password (never production's,
  which lives only in Secret Manager). It holds real emails (`users`, activity log): only the two
  developers use it. `lfae_test` stays for the automated tests only.
- **`pnpm start:prod-api`** in LFAE.Client: a second proxy file sending `/api/**` to production, to
  browse real content locally. Signing in can't work there (Google returns to the production
  domain and the cookie stays there), so nothing can be written to production from a laptop.
- **An environment badge** in the dashboard sidebar ("Local", "Testing"; none in production), so
  nobody edits in the wrong place. Optional.
- **Docs pending (Isaac, 2026-12-14), in `LFAE.Docs` with B.5:** a page on testing locally (the
  local API with `lfae-db`, `pnpm start:prod-api` to browse real content, `scripts/smoke-native.sh`)
  and a page on testing against the test database (the Neon `dev` branch: pointing `.env` at it, its
  own password, and that it holds real emails). Written once both exist, so they describe what
  really runs.

Going live (step 7 of the deployment steps) comes with the final PR of `dev-api-restructure` into
`main`.

## `dev-churches` progress

Started 2026-12-14 from `dev-api-restructure` (phase A of the deployment already merged). Same pace
as `dev-users`: explain, propose, apply, check, commit, then pause; Isaac writes the simpler parts.
API only: the client is adapted after this branch is reviewed (see [Order and scope](#order-and-scope)).
The design is in [Churches](#churches), [Contacts](#contacts) and the trash in
[Users and roles](#users-and-roles).

| Part | What                                                                                                                                     | What for                                                                              | State            |
| ---- | ---------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------- | ---------------- |
| 1    | Migrations, one file per topic: `V4_0` churches + `church_translations`, `V4_1` meeting types + meetings, `V4_2` consents, `V4_3` images | The tables and their checks (slug format, coordinates, trash columns) before any Java | Done (`f4ebdcb`) |
| 2    | Entities and repositories                                                                                                                | Java reads and writes those tables                                                    | Done (`2b1e278`) |
| 3    | Public endpoints: `GET /api/churches` (country filter, language) and `GET /api/churches/{slug}`                                          | What the website shows: no trashed churches, contact or `null`, meetings, cover       | Done (3.4)       |
| 4    | Dashboard: create, edit, move to the trash; slug suggestion and duplicates; `activity_log` lines                                         | Owners and editors manage churches; contributors only read them                       | Done             |
| 5    | Contacts with consent                                                                                                                    | A contact can't be saved without a current consent; removing it withdraws it          | Done             |
| 6    | Meetings and the meeting types catalog                                                                                                   | Meetings inside each church; owners translate and rename types                        | Done             |
| 7    | Trash: list, restore, delete for good (owners); the 90-day purge in housekeeping                                                         | The safety net instead of fewer permissions                                           | Done             |
| 8    | Images: the storage interface, upload checks (WebP, size, width), alt text, cover and gallery order, file deletion after commit          | Photos without waking the API on visits                                               | Done             |
| 9    | Tests (security table rows, each role), `scripts/smoke-native.sh`, docs (`.env.example`, `CLAUDE.md`, `LFAE.Docs`), then the PR          | Same bar as `dev-users`; the native image still works                                 | Done             |

**Decided with Isaac (2026-12-14, before part 1).** Claude writes every part, a small piece at a
time, explains it and pauses for review; Isaac may take over any piece he wants to write.

- `churches`: `id` (UUID), `type` (`church` / `mission_center`), `slug` (unique, format check),
  `country_code` (required, FK `countries`), `city` (required, the **local** name: "Lisboa"),
  `address` (optional), `latitude` `NUMERIC(8,6)` and `longitude` `NUMERIC(9,6)` (optional, range
  checks, both or neither), `contact_name` / `contact_email` / `contact_phone` (optional; consent
  checked in part 5), `created_at` / `created_by`, `updated_at` / `updated_by`, `deleted_at` /
  `deleted_by` (both or neither).
- `church_translations`: per language, an optional `name` and an optional translated `city`
  ("Lisbon"), at least one of them. **Translations are always optional**: the name falls back to
  English (the English name is required, checked by the API) and the city to `churches.city`.
- **The slug is unique among trashed churches too** (Claude's small decision), so restoring one
  never clashes; the dashboard says the slug belongs to a church in the trash.
- **Editors can move churches to the trash** (Isaac): an owner restores it within 90 days, and the
  activity log says who did it.
- **Contributors read churches in the dashboard** (GET only), because they pick the church of an
  event; they can't create, edit or trash them.
- **Meeting types catalog** (part 6): each type shows how many churches use it, and which. "Replace
  with…" moves every meeting of a type to another type at once (duplicates), so it can be deleted.
- **Uploads** (part 8): the dashboard converts JPG and PNG to WebP in the browser (check that Safari
  can encode WebP; if not, a small converter in the page). iPhones usually turn HEIC into JPG when
  uploading. **SVG is rejected**: it isn't a photo and can carry scripts.
- **For events** (Isaac): a church with upcoming events can't go to the trash. The dashboard lists
  those events so they are moved to another church or place first; how to unlink them is designed
  with events.
- **Consents block deleting a church for good** (`V4_2`, `ON DELETE RESTRICT`): part 7 decides
  whether purging a church deletes its consents or keeps them as proof. It depends on how long proof
  is kept after a withdrawal, still to ask whoever handles data protection (see [Contacts](#contacts)).
- **Church descriptions** (2026-12-14, part 3): the client's detail page shows a description, so
  `church_translations` got an optional `description` (`TEXT`, up to 4000 characters, paragraphs split
  by a blank line, written by the ministry), falling back to English.
- **The V4 migrations can still be edited** (Isaac, 2026-12-14): nothing is deployed and only
  `lfae_test` had them, so `V4_0` was changed in place and the V4 tables in `lfae_test` were dropped
  (with their `flyway_schema_history` rows) for the tests to recreate them. **Once deployed, never
  edit an applied migration**: add a new one.
- **Street maps** (for the client's adaptation): the detail page's street maps are fixed images in
  the client, so a church created in the dashboard has none. To solve when the client is adapted.
- **Contributors don't add meetings or photos, for now** (Isaac, 2026-12-22). The question, from
  2026-12-14: should contributors add meetings (existing types only) and photos to churches? Claude
  recommended **no for now**:
  contributors are the youths and their job is events; a wrong meeting time sends a visitor to a
  closed door; photos of people go through Isaac (photo library and consent), and event photos will
  be theirs anyway. If it's ever missed, the least risky step is meetings only, with existing types,
  every change in the activity log.

### Parts done, piece by piece

Every piece was explained to Isaac, reviewed by him, then committed and pushed. The tests write to
`lfae_test` and roll back.

| Piece | What                                                                                                                   | Commit    |
| ----- | ---------------------------------------------------------------------------------------------------------------------- | --------- |
| —     | Decisions recorded before part 1                                                                                       | `076b424` |
| 1     | `V4_0` churches + `church_translations`                                                                                | `b8a3156` |
| 1     | `V4_1` `meeting_types` + `meeting_type_translations` + `church_meetings`                                               | `3a3664e` |
| 1     | `V4_2` `consents`                                                                                                      | `a7f50ca` |
| 1     | `V4_3` `images` + `image_translations` + `church_images`                                                               | `f4ebdcb` |
| 2.1   | `ChurchType` (+ converter), `Church`, `ChurchTranslation`, `ChurchRepository`; 6 tests                                 | `2e8075e` |
| 2.2   | `MeetingType`, `MeetingTypeTranslation`, `ChurchMeeting`, `WeekdayConverter`, `MeetingTypeRepository`; 5 tests         | `871d3a3` |
| 2.3   | `ConsentPurpose` (+ converter), `Consent`, `ConsentRepository`; 4 tests                                                | `f31ea54` |
| 2.4   | `Image`, `ImageTranslation`, `ImageKind` (+ converter), `ChurchImage`, their repositories; 5 tests                     | `2b1e278` |
| 3.0   | `description` in `church_translations` (`V4_0` edited in place)                                                        | `dde5098` |
| 3.1   | Response DTOs and a JSON shape test                                                                                    | `c707efe` |
| 3.2   | `Translation`, `Translations`, `CountryTranslationRepository`, `PublicChurchService`; 9 tests                          | `840b0b7` |
| 3.3   | `ChurchController`, the public `GET` rule in `SecurityConfig`, the rows in `SecurityRulesTest`                         | `b298835` |
| 3.4   | `ChurchControllerTest` (the JSON through HTTP, the 404, `?country=`); `PUT` refused; 4 tests                           | `b342c7b` |
| 4.1   | Dashboard DTOs (`ChurchRequest`, its translations, the list and form answers); 5 tests                                 | `4e5201f` |
| 4.2   | `Slugs` in `utils/` (`fromText`, `suggest`); 9 tests                                                                   | `c01c279` |
| 4.3   | `CountryNameService` (refactor, own commit); `DashboardChurchService` reads the list (`?lang=`) and the form; 12 tests | this one  |

**Taken while writing the migrations (part 1):**

- Each table follows `users`: `created_at` without a `DEFAULT` (the API sets it from its `Clock`),
  `created_by` empty only for rows added by a migration, and the "both or neither" checks
  (coordinates, trash, withdrawal).
- Optional text is `NULL`, never `''` (checks on every optional column), so the API checks one case.
- `contact_email` is lowercase, like `users.email`.
- **Meetings:** `weekday` is ISO (1 = Monday … 7 = Sunday, like Java's `DayOfWeek`); `start_time` is
  the church's local time with no time zone; no end time; no audit columns (the activity log covers
  them); no seeded meeting types (the ministry names them in the dashboard). A church can't have the
  same type, day and time twice, so "Replace with…" (part 6) must drop the duplicates it creates.
- **Meeting type names** are unique per language ignoring case and surrounding spaces (a unique index
  on `LOWER(TRIM(name))`), which prevents most duplicates before "Replace with…" is needed.
- **Consents:** `given_at` is a `DATE`; `note` is required (a consent without it proves nothing);
  `withdrawn_by` was added (who withdrew it, like the trash); `church_id` is `RESTRICT` (see above).
- **Images:** only `image/webp`; width up to 1920 and 2 MB in the table (the gallery's 1200 px and the
  ~20 photos are checked by the API); an image belongs to one church only (`church_images`' key is
  `image_id`); one cover per church (partial unique index); gallery positions are unique but checked
  at the commit (`DEFERRABLE INITIALLY DEFERRED`) so two photos can swap; `church_id` is `RESTRICT` so
  the API deletes a church's images (and then their files) before the church, leaving no orphans.

**Taken while writing the entities (part 2):**

- Same shape as `User`: getters, a constructor with what is required, `UUID` for `*_by`.
- Enums stored in lowercase get a converter like `RoleConverter` (`ChurchType`, `ConsentPurpose`,
  `ImageKind`); the converters use plain `if`s, not ternaries.
- **The entities guard themselves:** blank optional text becomes `null`, the contact email is
  lowercased, names and cities are trimmed; `setPosition(lat, lng)` takes both numbers together;
  `moveToTrash` and `Consent.withdraw` refuse a `null` user with a clear message (a test found that
  the table's check would otherwise fail with an unreadable SQL error).
- Translations and meetings are lists inside their owner (`cascade = ALL, orphanRemoval = true`):
  saving the church saves them, removing one from the list deletes its row. Images are not inside
  `Church`: they are uploaded and deleted on their own (part 8).
- **Created through named methods** where a wrong combination is possible: `Consent.forChurchContact`
  (purpose and church always together), `ChurchImage.cover` / `ChurchImage.galleryPhoto` (a cover has
  no position, a gallery photo always has one). Their constructors are private.
- `Consent` and `Image` are never edited (`updatable = false`, no setters): a new email adds a new
  consent; a new photo is a new image. Only an image's texts change.
- `WeekdayConverter` is not `autoApply`: the fields that use it say so with `@Convert`.
- `ChurchImage` uses `@MapsId`: its key is its image's id.
- Smallint columns are `Short` in Java (Hibernate's `validate` checks the types).
- Repositories only have the queries a planned endpoint needs; the dashboard's lists come with part 4.
- **Testing a deferred constraint:** tests never commit, so the gallery position check would never
  run; the tests force it with `set constraints … immediate`, and one test proves it fails when it
  should.

**Taken while writing the public side (part 3, so far):**

- **Response shape** (`ChurchSummaryResponse`, `ChurchDetailResponse`): flat JSON (the detail repeats
  the summary's fields instead of nesting it); no internal id, dates or authors (that's for the
  dashboard); `weekday` lowercase (`"sunday"`, the client's `Weekday`); `startTime` as `"HH:mm"`;
  coordinates as exact numbers; missing values sent as `null`, never left out; `description` as a
  list of paragraphs (empty, not `null`); `contact` is `null` when the church has none; `cover` is
  `null` without a cover.
- **Fallbacks, each text on its own:** name, description, meeting type and alt text fall back to the
  default language (English); **the city falls back straight to its local name**, never to English
  (a Spanish visitor reads "Lisboa", not "Lisbon"). A language that is unknown or inactive is answered
  entirely in the default language (`DisplayLanguageResolver`, as `/api/languages` does).
- **`Translation` interface** (`getLanguage()`), implemented by the four translation entities, so
  `Translations.pick` / `Translations.in` work for all of them.
- **Order of the list:** by country name, then city, with a `Collator` for the requested language
  ("Ávila" sorts with the A's). Meetings by weekday (Monday first) and then time.
- **An unknown country** gives an empty list, not an error.
- **No query per church:** `hibernate.default_batch_fetch_size=50` loads lazy lists in batches; the
  country names and the covers are read once per request.
- **Image URLs** are `lfae.images.base-url` plus the storage key (a missing trailing slash is added).
  Production: `https://images.lifeforall-europe.org/`. Locally the value is a placeholder until part 8
  decides how local files are served.

**Taken while testing the public side (part 3.4):**

- `ChurchControllerTest` checks what only HTTP shows: field names, formats (`"church"`, `"10:30"`,
  coordinates as numbers), `null` sent rather than left out, `[]` for an empty gallery, the 404 with
  `RESOURCE_NOT_FOUND`, and `?country=` (any case; an unknown country is `200 []`). The fallbacks and
  the order stay in `PublicChurchServiceTest`.
- It only checks the end of `cover.url`: the start comes from `lfae.images.base-url`, which depends
  on the environment.
- `SecurityRulesTest` also refuses `PUT /api/churches/{slug}`, next to `POST` and `DELETE`.
- No `Cache-Control` on these answers yet: caching public endpoints is a decision left for later
  (see [Part 3.5, done](#part-35-done-2026-12-03)).

### Part 4, in pieces

Agreed with Isaac on 2026-12-16. Part 4 covers seeing, creating, editing and trashing churches from
the dashboard. Contacts come in part 5, meetings in 6, restoring and purging in 7, images in 8.

| Route                                                     | Who                  | What for                                                 |
| --------------------------------------------------------- | -------------------- | -------------------------------------------------------- |
| `GET /api/dashboard/churches?lang=`                       | Every signed-in user | The dashboard's list, in its language, without the trash |
| `GET /api/dashboard/churches/{id}`                        | Every signed-in user | One church with every translation, for the form          |
| `POST /api/dashboard/churches`                            | Owners and editors   | Create; 201 with `Location`                              |
| `PUT /api/dashboard/churches/{id}`                        | Owners and editors   | Save the whole form                                      |
| `DELETE /api/dashboard/churches/{id}`                     | Owners and editors   | Move to the trash; 204                                   |
| `GET /api/dashboard/churches/slug-suggestion?city=&name=` | Owners and editors   | A free slug for the form                                 |

| Piece | What                                                                                                      | State            |
| ----- | --------------------------------------------------------------------------------------------------------- | ---------------- |
| 4.1   | The dashboard's DTOs and a JSON and validation test                                                       | Done (`4e5201f`) |
| 4.2   | `Slugs` in `utils/`: `fromText` and `suggest`                                                             | Done             |
| 4.3   | `DashboardChurchService`: read the list and one church                                                    | Done             |
| 4.4   | Create and edit: the English name, a free slug, a known country and languages; `activity_log` lines       | Done (`b8a2d4c`) |
| 4.5   | Move to the trash and its `activity_log` line                                                             | Done (`ce42dbc`) |
| 4.6   | `DashboardChurchController`, the rules in `SecurityConfig`, the rows in `SecurityRulesTest`, an HTTP test | Done             |

**Decided for part 4** (Claude's small decisions, accepted by Isaac):

- **Dashboard routes use the UUID**, so editing a slug breaks nothing there (already decided).
- **`PUT`, not `PATCH`**: the form always sends every field, so replacing everything is simpler to
  follow and to test.
- **The API suggests the slug** (`Slugs.suggest`): the city's (`gijon`), else the name's
  (`madrid-centro`), else the name's with the first free number (`madrid-centro-2`). One place
  removes the accents, so client and API never disagree.
- **A slug in use is a `409`** with `CHURCH_SLUG_TAKEN`, or `CHURCH_SLUG_IN_TRASH` when a trashed
  church has it, so the dashboard can say "restore it or pick another".
- **Data errors are a clear `400`, never a `500`:** a missing English name, an unknown country or
  language, one coordinate without the other.
- **Activity lines reuse `CREATE`, `UPDATE` and `DELETE`** with target type `church` and the English
  name. In the client, `activity-labels.ts` needs the noun "the church " in `TARGET_NOUNS` and a
  "Churches" chip in `ACTIVITY_KINDS`: noted for when the client is adapted.
- **Not in part 4:** "no trash while it has upcoming events" waits for events.
- **The trash is its own section, not a filter** (Isaac, 2026-12-17): it has other actions (restore,
  delete for good, owners only) and other columns (who trashed it, when, days left before the 90-day
  purge). The API gets its own route in part 7 (`GET /api/dashboard/churches/trash`); the dashboard
  shows it as a "Trash" tab inside Churches. So the normal list never includes trashed churches.
- **The dashboard's list takes `?lang=`** (Isaac, 2026-12-17), because the dashboard will get a
  language picker like the website's. Names and countries come in that language, falling back to
  English, and the list sorts in it. Unlike the website, **any existing language is accepted, active
  or not** (`DisplayLanguageResolver.resolveForDashboard`), so content can be reviewed before a
  language goes live; an unknown one gives English. The form (`GET …/{id}`) has no `?lang=`: it
  already brings every language. The dashboard's fixed texts are the client's i18n, not the API's.
- **The list sends both city names** (Isaac, 2026-12-17): `city` is the local name, as stored and
  edited ("Lisboa"); `localizedCity` is the one in the dashboard's language ("Lisbon"), `null` when
  there is none or it reads the same. The client shows "Lisboa / Lisbon" or just "Lisboa", so the
  format can change without touching the API.
- **`CountryNameService`** (refactor before 4.3): the country names lookup moved out of
  `PublicChurchService`, so both services share it; it needs the database, so it is a service, not a
  `utils/` helper. The three `Collator` lines that sort the lists stay in each service: sharing them
  would need generics and read worse than three repeated lines.

**Taken while writing 4.1 and 4.2:**

- `ChurchRequest` is the same form for creating and editing. Its compact constructor runs before
  `@Valid`: it trims, turns empty fields into `null` (`Texts.trimToNull`) and uppercases the country.
  The annotations copy the table's checks (slug pattern, sizes, coordinate ranges and 6 decimals), so
  bad data is a `400` naming the field.
- "Both coordinates or neither" is `@AssertTrue isPositionComplete()`; its error names the field
  `positionComplete`.
- A language the form left empty (`ChurchTranslationRequest.isEmpty()`) is skipped when saving,
  never stored as an empty row.
- The dashboard's answers have **no fallback** (a text never written is `null`, so the form shows the
  field empty) and the description is **one text** for the textarea, not a list of paragraphs.
- `Slugs.fromText` spells out letters that NFD can't split (`ß` → `ss`, `ø` → `o`, `ł` → `l`…),
  drops accents, turns any run of symbols into one hyphen and cuts at 100 characters without a
  trailing hyphen. `suggest` takes "is it taken?" as a `Predicate`, so it is tested without a
  database; the service passes `churchRepository::existsBySlug`, which counts the trash too.
- `UpdateUserRequest` and `CreateUserRequest` keep their own `trim()`: there an empty text must not
  become `null`, because in the users' `PATCH` `null` means "leave it as it is".

**Taken while writing 4.4:**

- **Every check runs before the first change.** A changed church is flushed by the next query, so a
  taken slug would fail on the unique constraint instead of giving our `409`. Two people taking the
  same slug at the same moment still get `DATA_INTEGRITY_VIOLATION` (409).
- **Codes:** 400 `CHURCH_NAME_REQUIRED`, `UNKNOWN_COUNTRY`, `UNKNOWN_LANGUAGE`, `DUPLICATE_LANGUAGE`;
  409 `CHURCH_SLUG_TAKEN`, `CHURCH_SLUG_IN_TRASH`. The client needs them in `ERROR_I18N_KEYS`.
- The required name is the one in the **default language** (English today), not "en" written in code.
- **Inactive languages are accepted**, so texts can be written before a language goes live.
- **Saving without changes** keeps `updated_at` and logs nothing, as with users and languages.
- **Translations are edited in place**, never all replaced: Hibernate inserts before it deletes, so a
  new "en" row would clash with the old one.
- A church in the trash can't be edited (`404`): restore it first.
- **Known limit:** if two people edit the same church at once, the last save wins, without a warning.

**Taken while writing 4.5:**

- **Trashing a church twice is a `404`**, so its 90 days always count from the first time.
- It doesn't change `updated_at`: trashing isn't editing.
- The activity line is `DELETE`; deleting for good (part 7) will be `PURGE`.
- The line has the name in the default language, or the **city** when there is none (the default
  language changed after the church was saved): the table requires a name.

**Taken while writing 4.6:**

- **The slug suggestion's rule goes before `churches/*`** in `SecurityConfig`: the first match wins,
  and the wider rule would open it to contributors.
- It answers `{ "slug": … }`, `null` while nothing usable is typed.
- `SecurityRulesTest` has a new access level, `OWNER_OR_EDITOR`.
- The form can send back in the `PUT` what the `GET` gave it: the id and dates are ignored.

### Part 5, in pieces

Agreed with Isaac on 2026-12-20. The contact travels in the church form (`POST` and `PUT`
`/api/dashboard/churches`) as a `contact` object, `null` when the church has none: one save for
everything.

| When saving                            | What the API does                                                   |
| -------------------------------------- | ------------------------------------------------------------------- |
| A contact is added                     | Needs a new consent: the date and a note                            |
| The email or phone is added or changed | Needs a new consent                                                 |
| Only the name changes                  | Keeps the consent, unless the form sends a new one (another person) |
| Only the email or phone is removed     | Keeps the consent: less is published                                |
| The contact is removed                 | Deletes its data and withdraws the consent                          |

| Piece | What                                                                        | State |
| ----- | --------------------------------------------------------------------------- | ----- |
| 5.1   | The DTOs of the contact and its consent, with validation                    | Done  |
| 5.2   | The rules above, in a class of their own, and `contact` in `ChurchRequest`  | Done  |
| 5.3   | The contact and its current consent in the form's answer, and the HTTP test | Done  |

- **A contact needs a name, plus an email or a phone** (Isaac, 2026-12-20). The table is looser.
- **Another person with the same email** (Isaac, 2026-12-20): the API can't tell it from a fixed typo,
  so the dashboard asks "Is this another person?" when the name changes and, if so, asks for a new
  consent. For the client.
- **Contributors see the contact, not the consent's note** (Isaac, 2026-12-20): the contact is already
  public, but the note can say where a signed paper is kept.
- **A missing consent is a `400`** with `CONTACT_CONSENT_REQUIRED`, and nothing is saved.
- **The request says `newConsent`, the answer `currentConsent`**, so sending back what was read never
  records the same consent twice.
- The activity log gets the usual "church edited" line, without the contact's data.

**Taken while writing 5.3:**

- `GET …/{id}` answers `contact` with its `currentConsent` (`givenAt`, `note`, `recordedAt`), or
  `null`. Contributors get `note: null`; the answers to `POST` and `PUT` always have it (only owners
  and editors make them). The website never sees the consent.
- `findById` takes the viewer's role; the controller passes `LfaeUser.role()`.
- **For the client:** `ERROR_I18N_KEYS` needs `CONTACT_CONSENT_REQUIRED`, `CONSENT_DATE_IN_FUTURE` and
  the six codes of 4.4; the form asks "Is this another person?" when the name changes and sends
  `contact: null` when there is none.

**Taken while writing 5.2:**

- The rules live in `ChurchContactService` (`check`, `isUnchanged`, `apply`), called by
  `DashboardChurchService` inside its transaction, checks first as in 4.4.
- A future `givenAt` is a `400` with `CONSENT_DATE_IN_FUTURE`. "Today" is Madrid's: the server runs on
  UTC, and Portugal is an hour behind Madrid, so no church's today is refused.
- The same phone written differently (`+351 912 345 678`, `+351912345678`) needs no consent.
- A new email or phone adds a consent and leaves the old one as it was: nobody withdrew it, and only
  the newest counts. A withdrawn contact that comes back needs a new consent, even for the same person.

### Part 6, in pieces

Agreed with Isaac on 2026-12-22.

**A church's meetings** travel in the church form, like the contact: a list of
`{ meetingTypeId, weekday, startTime }` (`"sunday"`, `"10:30"`) that replaces the stored one. An
unknown type is a `400` `UNKNOWN_MEETING_TYPE`; the same meeting twice, `400` `DUPLICATE_MEETING`. Rows
are kept in place when they match, as with translations (4.4). The form gets the type's id and takes
its name from the catalog.

**The catalog** (`/api/dashboard/meeting-types`):

| Route                | Who                  | What for                                                       |
| -------------------- | -------------------- | -------------------------------------------------------------- |
| `GET ?lang=`         | Every signed-in user | Each type in the dashboard's language, with its church count   |
| `GET /{id}`          | Every signed-in user | Every name, and the churches using it                          |
| `POST`               | Owners and editors   | Create a type with its names (the default language's required) |
| `PUT /{id}`          | Owners               | Rename and translate                                           |
| `POST /{id}/replace` | Owners               | Move its meetings to another type, drop duplicates, delete it  |
| `DELETE /{id}`       | Owners               | Only when unused: else `409` `MEETING_TYPE_IN_USE`             |

| Piece | What                                                               | State |
| ----- | ------------------------------------------------------------------ | ----- |
| 6.1   | The DTOs, with validation                                          | Done  |
| 6.2   | Catalog: list, read, create, edit                                  | Done  |
| 6.3   | Catalog: replace and delete                                        | Done  |
| 6.4   | Meetings in the church form                                        | Done  |
| 6.5   | Controller, `SecurityConfig`, `SecurityRulesTest` rows, HTTP tests | Done  |

- **Editors create types with their translations** (Isaac, 2026-12-22), e.g. from the church form's
  dropdown, but only owners rename, replace or delete them.
- **"Replace with…" deletes the old type** in the same step (Isaac, 2026-12-22): an unused duplicate
  is no use. The activity log records it as a deleted type.
- **A name can't be shared by two types in any language** (Isaac, 2026-12-23), ignoring case: a list
  falling back to English could otherwise show two types with one name. One type may repeat a name
  across its own languages ("Culto" in Spanish and Portuguese). A taken name is a `409`
  `MEETING_TYPE_NAME_TAKEN`; the table's index stays per language, looser but not in the way.
- Churches in the trash count as using a type.

**Taken while writing 6.3:**

- "Replace with…" also moves the meetings of churches in the trash: restoring one must not bring back
  a deleted type. A church that already has the same day and time with the other type keeps only that.
- It flushes the moved meetings before deleting the type (the table refuses a type with meetings).
- The churches it touches keep their `updated_at` and get no line of their own: nobody edited their
  form. The log has one `DELETE` line for the type.
- Codes: 400 `SAME_MEETING_TYPE`, 400 `UNKNOWN_MEETING_TYPE` (also used by 6.4), 409 `MEETING_TYPE_IN_USE`.
- **The default-language name stays required** (Isaac, 2026-12-23): the activity line falls back to
  another name only when the default language changed after the record was saved, so deleting it
  isn't blocked. A last resort, never a way around the rule; written in `CLAUDE.md` for later modules.

**Taken while writing 6.4:**

- `ChurchMeetingService` (`findTypes`, `isUnchanged`, `apply`, `toResponse`), called by
  `DashboardChurchService` like the contact. `meetings` is required: `[]` for none, so a missing field
  is a `400`, never every meeting deleted by accident.
- A meeting is its type, day and time (the table's constraint); the same list in another order is no
  change. Kept meetings keep their row. The form gets them Monday first, then by time.
- New code: 400 `DUPLICATE_MEETING`.
- **Tests use pools of 3 connections** (`src/test/resources/config/application.properties`): each
  cached test context had its own pool of 10, and PostgreSQL's 100 ran out.
- **Refactor before 6.2:** `Translations.defaultFirst` and `Languages.findEach` (`utils/`) and
  `Church.nameOrCity` came out of `DashboardChurchService`, so the catalog shares them.

### Part 7, in pieces

Agreed with Isaac on 2026-12-23. Every route is owners only, under `/api/dashboard/churches/trash`:

| Route                | What for                                                                       |
| -------------------- | ------------------------------------------------------------------------------ |
| `GET ?lang=`         | The trashed churches: name, city, country, who trashed it, when, and `purgeAt` |
| `POST /{id}/restore` | Back on the website as it was; never clashes, since it kept its slug           |
| `DELETE /{id}`       | Delete for good, with its texts and meetings                                   |

| Piece | What                                                                                              | State |
| ----- | ------------------------------------------------------------------------------------------------- | ----- |
| 7.1   | The trash list                                                                                    | Done  |
| 7.2   | Restore and delete for good by hand; the consents migration and `ended_at`                        | Done  |
| 7.3   | Housekeeping: purge after 90 days, delete consents ended longer ago than `lfae.consents.keep-for` | Done  |
| 7.4   | Controller, `SecurityConfig`, `SecurityRulesTest` rows, HTTP tests                                | Done  |

- **The API sends `purgeAt`** (`deletedAt` + 90 days), not the days left: the dashboard counts them, so
  an open page never shows a stale number. The list is sorted by it, the next to go first.
- Restoring logs `RESTORE` and keeps `updated_at`; deleting for good logs `PURGE`, with no user when
  the housekeeping does it. Its photos and their files go with it (part 8.5).
- **Consents are kept when their church is deleted for good** (Isaac, 2026-12-23, option A): they stay
  without a church, with its name copied, because deleting proof can't be undone. A migration lets
  `church_id` be empty after a purge and adds the copied name.
- **Every consent gets `ended_at`** (Isaac, 2026-12-23): when it stopped counting, because the contact
  was removed (also `withdrawn_at` / `withdrawn_by`), a new consent replaced it (this changes 5.2:
  the old one used to stay as it was) or its church was deleted for good. The housekeeping deletes
  consents ended longer ago than `lfae.consents.keep-for`: **2 years for now**, like the activity log,
  until whoever handles data protection answers. Space isn't the reason (a few hundred bytes each):
  not keeping personal data longer than needed is.

**Taken while writing 7.2:**

- `V4_4`: `church_name` and `ended_at`; `fk_consents_church` is `ON DELETE SET NULL`; a consent without a
  church must have ended, and a withdrawn one too. It fills `ended_at` for older rows (withdrawn: then;
  replaced: when the next one was recorded). That backfill has only run on empty tables.
- `ChurchTrashService.purge(actorId, church)` ends and names the consents, flushes, then deletes the
  church; the housekeeping (7.3) calls it with no user. `Consent.keepAfterChurchPurge` also drops the
  in-memory link to the church: Hibernate refuses to save an entity pointing to a deleted one.
- Restoring or purging a church outside the trash is a `404`.
- ~~Until part 8, purging a church with photos is a `409` `DATA_INTEGRITY_VIOLATION`~~: fixed in 8.5,
  the purge deletes the photos first.

**Taken while writing 7.3:**

- Two housekeeping jobs, each in its own transaction: churches trashed more than 90 days ago (one
  `PURGE` line each, no user) and consents ended before `now - lfae.consents.keep-for` (`P2Y`, the
  ISO format, in `application.properties`). The result adds `churchesPurged` and `consentsDeleted`.
- Churches go first: a purged church's consents end at that moment, so they wait their two years.

**Taken while writing 7.4:**

- `ChurchTrashController` answers `204` to restore and delete for good. Its three rules sit **before**
  the dashboard's `churches/*` rules in `SecurityConfig`: the first match wins, and `GET churches/*`
  is open to every signed-in user, so editors and contributors would have read the trash.
- The HTTP tests go through the whole path as an owner: create with a contact, trash, list, restore;
  delete for good and find the consent kept with the church's name; `404` outside the trash.

### Part 8, in pieces

Agreed with Isaac on 2026-12-23. Owners and editors only (contributors add no photos); a church in
the trash is a `404`, as when editing it. Under `/api/dashboard/churches/{id}`:

| Route                      | What for                                                                          |
| -------------------------- | --------------------------------------------------------------------------------- |
| `POST /images`             | Upload with its texts: the cover (replaces the old one) or a gallery photo (last) |
| `PUT /images/{imageId}`    | Edit the alt text and caption in each language                                    |
| `PUT /gallery`             | The new order: every gallery id, in order                                         |
| `DELETE /images/{imageId}` | Delete it; the gallery closes the gap                                             |

| Piece | What                                                                                                       | State |
| ----- | ---------------------------------------------------------------------------------------------------------- | ----- |
| 8.1   | `ImageStorage` and `LocalImageStorage`; the folder served at `/images/` outside production                 | Done  |
| 8.2   | Reading the WebP header in `utils/` (really WebP, width and height); Spring's 2 MB upload limit            | Done  |
| 8.3   | Upload: 1920 px cover, 1200 px gallery, 20 photos; alt text in the default language required; `ImageFiles` | Done  |
| 8.4   | Edit texts, reorder, delete                                                                                | Done  |
| 8.5   | The purge deletes the photos and their files; the dashboard's church gets its cover and gallery            | Done  |
| 8.6   | Controller, `SecurityRulesTest` rows, HTTP tests                                                           | Done  |

- **The photo and its texts come in one request** (Isaac, 2026-12-23): uploading first and writing
  the alt text later could leave a photo without one, which the default-name rule forbids.
- **Every photo change logs one `UPDATE` line on the church** (Isaac, 2026-12-23), so the client needs
  no new words in `activity-labels.ts`.
- The file's key is made by the API (`churches/<uuid>.webp`), never from the uploaded file's name.
- **A guide to learn from** (Isaac, 2026-12-23): [docs/images.md](docs/images.md) explains how photos are
  stored, step by step. Each piece updates it.

**Taken while writing 8.1:**

- `LocalImageStorage` writes to `lfae.images.local-dir` (`storage/images`, ignored by git;
  `target/test-images` in tests) through a temporary file, so a half-written photo is never served. A
  key in use is refused, and a key that would leave the folder is an error. The folder is created by
  the first save, so a read-only disk never stops the API starting.
- `LocalImagesConfig` serves it at `/images/`, cached for a year (`immutable`), when
  `lfae.images.serve-local` is true (false in `application-prod.properties`). It reads the flag at
  startup instead of using `@ConditionalOnProperty`: the native image fixes conditions at build time.
- `GET /images/**` is public; `SecurityRulesTest` has its row, left out of the "every controller
  endpoint" check. Spring Security's `nosniff` header covers the files too.
- **Production has no storage until phase B:** `LocalImageStorage` would write to the container's
  disk, which Cloud Run throws away. The R2 implementation replaces it there.

**Taken while writing 8.2:**

- `Webp.read` walks the RIFF chunks and returns width, height, `animated` and `hasMetadata` (EXIF or
  XMP); it is empty for anything malformed, and decides nothing: 8.3 applies the rules. Chrome's
  `canvas.toBlob` always writes `VP8X` + `ICCP` (+ `ALPH` with transparency) + the picture, so the
  first-bytes shortcut wouldn't do. The tests use three files encoded by Chrome.
- **Uploads with EXIF or XMP will be refused** (8.3): they may carry GPS, and the browser's re-encoding
  never adds them, so only a file that skipped the dashboard's conversion has them.
- Upload limits: 2 MB per file, 3 MB per request, answered as `413` `IMAGE_TOO_LARGE`;
  `server.tomcat.max-swallow-size=5MB` so the browser receives that answer. MockMvc skips these
  limits: a test against the real server comes with the endpoint (8.6).

**Taken while writing 8.3:**

- **Refactor first** (its own commit): `ImageUrls` (`storage/`) builds a photo's address for every
  service; `Translations.sentByLanguage` replaces the copies in the church and meeting type services.
- `ImageFiles` came forward from 8.4, because replacing a cover already deletes a file: it saves a file
  at once and deletes it if the transaction rolls back, and deletes a file only after the commit. It
  refuses to run outside a transaction. Deletion failures after the commit are logged, never errors.
- `ChurchImageService.upload`: every check before the first change. A new cover deletes the old one's
  rows and flushes before inserting (one cover per church; Hibernate inserts before it deletes); a
  gallery photo goes after the last position. The church's `updated_at` moves and one `UPDATE` line
  is written. A cover with a caption is refused (`COVER_CAPTION_NOT_ALLOWED`): the website never shows
  it. `ChurchRepository.findByIdAndDeletedAtIsNull` is the lookup for changes.
- Codes: 400 `IMAGE_ALT_REQUIRED`, `COVER_CAPTION_NOT_ALLOWED`, `IMAGE_NOT_WEBP`, `IMAGE_ANIMATED`,
  `IMAGE_HAS_METADATA`, `IMAGE_TOO_WIDE`, `IMAGE_TOO_LARGE` (the service's guard behind Spring's 413);
  409 `GALLERY_FULL`.

**Taken while writing 8.4:**

- `updateTexts` takes the whole list (a language left out is deleted), edits the rows in place and
  logs nothing when unchanged. `reorderGallery` takes every gallery id: anything else (missing, extra,
  repeated) is `409 GALLERY_CHANGED`, so the dashboard reloads; the same order logs nothing.
- `delete` moves the later gallery photos up one place; the deferred unique check lets positions
  clash until the commit, and the tests force it with `set constraints … immediate`.
- A photo id from another church is a `404`, like an unknown one.

**Added later: the cover's framing** (branch `dev-cover-framing`, 2026-12-28), asked for by Isaac after the
review of the public churches pages, and done before the events because their photos will use it:

- The file isn't cropped: `V4_7` adds `focus_x`, `focus_y` and `zoom` to `images`, and the website reads them as
  CSS (`docs/images.md`, "The cover's framing").
- `updateTexts` is now `update`: it saves the texts and, if it comes, the framing. Without one it keeps the
  stored one, so the website already published keeps working. Deploy the API before the client.
- Next: the editor in the dashboard and the public pages, in LFAE.Client.

**Taken while writing 8.5:**

- `ChurchTrashService.purge` calls `ChurchImageService.deleteAllOf` after the consents: rows now,
  flushed (`church_images` is `RESTRICT`), files after the commit. **The `409` noted in 7.2 is gone.**
  Deleting the photos writes no line of its own: the `PURGE` line covers it.
- `DashboardChurchResponse` gets `cover` (or `null`) and `gallery`, with every text as stored
  (`ChurchImageService.findPhotos`); contributors see them too, as they are public anyway.
- Tests: `ImageTestBeans` adds the photo service to the `@DataJpaTest` classes that need it, and
  `TestImages` saves photo rows without uploading.

**Taken while writing 8.6:**

- `ChurchImageController` under `/api/dashboard/churches/{id}`; the upload is multipart with a `file`
  part and a `data` part sent as `application/json` (the client's `FormData`, in docs/images.md). Four
  rules in `SecurityConfig`, owners and editors; `SecurityRulesTest` replaces `{imageId}` too.
- **Refactor first** (its own commit): `TestSessions` (test `support/`) saves a real Spring Session
  row, taken out of `SessionIntegrationTest` for the new server test.
- `ChurchImageServerTest` runs Tomcat on a random port: an upload of 2 MB + 1 KB and one of 4 MB both
  get `413 IMAGE_TOO_LARGE` (so `max-swallow-size` works), and files are gone only after real commits
  (replaced cover, deleted photo, church deleted for good). It empties the tables it used, on
  `lfae_test` only. No reactive classes in tests: `MultipartBodyBuilder` needs them.
- **For the client's adaptation:** the new codes in `ERROR_I18N_KEYS`; the church form shows `cover`
  and `gallery`; photo changes read as "edited the church" in the activity log (no new labels).

### Part 9, in pieces

Agreed with Isaac on 2026-12-23 (he took the three recommendations: the first three bullets below).

| Piece | What                                                                                                        | State |
| ----- | ----------------------------------------------------------------------------------------------------------- | ----- |
| 9.1   | Production refuses uploads (`503 IMAGE_STORAGE_UNAVAILABLE`) until R2: `lfae.images.storage=local\|none`    | Done  |
| 9.2   | Review tests and security rows; a JVM test that the native image can read the upload's `data` part          | Done  |
| 9.3   | `smoke-native.sh` with church data: public reads, the cover's URL, no `/images/` in prod, purge with photos | Done  |
| 9.4   | Docs: `.env.example`, `CLAUDE.md`, a developers page in LFAE.Docs on how photos are stored                  | Done  |
| 9.5   | The PR into `dev-api-restructure`, with what the client must change                                         | Done  |

- **No uploads in production until R2** (Isaac, 2026-12-23): `LocalImageStorage` would write to the
  container's disk, which Cloud Run throws away, so photos would "upload" and then vanish. A clear
  `503` is better. Chosen in a `@Bean` method, not `@ConditionalOnProperty` (native image).
- **Dashboard endpoints in the native image** (Isaac, 2026-12-23): the smoke check can't sign in
  with Google, so a JVM test checks the hints instead of faking a session in the script.
- **LFAE.Docs** (Isaac, 2026-12-23): only the developers page now; the dashboard's how-to pages wait
  for the client's churches page.
- `docs/images.md` explains uploading a photo locally (what happens, curl), at Isaac's request.

**Taken while writing 9.1:**

- `ImageStorageConfig` creates the storage from `lfae.images.storage`: `local` (`LocalImageStorage`,
  no longer a `@Component`) or `none` (`UnavailableImageStorage`, production); anything else stops the
  start. `none` refuses `save` with `ServiceUnavailableException` (a new `AppException`, 503) and
  ignores `delete`, so a purge still works. `LocalImagesConfig` refuses to start when it should serve
  a folder that isn't local.
- **The upload saves the file before its first database change** (it used to come after removing the
  old cover): a refusal from storage changes nothing. A rollback still deletes the file.
- Tests: `ImageStorageConfigTest` and `ImageStorageUnavailableTest` (production's two settings: the
  `503` keeps the old cover, and `/images/` is a `404`).
- **For the client:** `IMAGE_STORAGE_UNAVAILABLE` in `ERROR_I18N_KEYS` ("Photos can't be uploaded yet").

**Taken while writing 9.2:**

- **No hint was missing.** Spring's `ControllerMappingReflectiveProcessor` registers `@RequestPart`
  types like `@RequestBody` ones, and its binding registrar covers records (constructor, accessors)
  and enums (public methods and Jackson-annotated ones, so `@JsonValue dbValue()` too).
- `ControllerJsonHintsTest` applies that same registration to every controller and checks each
  record and `@JsonValue`/`@JsonCreator` reached from an endpoint. Without it, the test lists them
  all (checked by switching the registration off). It guards against reading JSON by hand in a
  controller, which only the native image in production would reveal. `CLAUDE.md` says so.
- Security rows: `SecurityRulesTest` already fails for any endpoint without a row; the churches,
  photos, trash and meeting type rows match what was agreed in parts 4–8. Nothing to change.

**Taken while writing 9.3:**

- **The smoke check found a real failure:** in the native image every lazy `@ManyToOne` failed
  (`Generation of HibernateProxy instances at runtime is not allowed when the configured
BytecodeProvider is 'none'`): `GET /api/churches`, the church page and the housekeeping's purge
  answered 500. The JVM tests can't see it, as the note below predicted.
- **Fix: Hibernate's build-time bytecode enhancement** (`org.hibernate.orm:hibernate-maven-plugin`,
  goal `enhance`, version `${hibernate.version}`). Lazy relations then use the real class with only
  its id (no proxy class), and changes are tracked as they are written. No entity's source changed;
  the 479 tests pass on the enhanced classes. `CLAUDE.md` explains it.
- The script inserts, by SQL, a church with a meeting, a cover and a gallery photo, and a mission
  centre 91 days in the trash with a photo. Checks: the list (trashed church left out, enums, the
  cover's R2 URL), the church page (description paragraphs, caption), `404` in the trash and for
  `/images/`, and the housekeeping purge deleting church and photo. 19 checks pass; 109 MiB in use.
- **No upload check:** without a session, Spring Security refuses the request (CSRF) before reading
  the multipart body, so it would prove nothing. Dashboard endpoints stay covered by 9.2's test.
- On failure the script prints the API log without the `at …` stack lines, which hid the error.

**Taken while writing 9.4:**

- `.env.example`: `LFAE_IMAGES_LOCAL_DIR` and `LFAE_IMAGES_BASE_URL`, both optional.
- `CLAUDE.md`: `storage/` and the new `support/` helpers in the tree; **the pattern for a new
  translated resource** (copy the churches: tables, `sentByLanguage`, default name required, edit rows
  in place, `pick` per text, the activity log's last resort); real-server tests; the current status
  with churches, meeting types and photos.
- LFAE.Docs: branch `dev-churches` (from `main`, where `dev-users` is merged) with
  "How photos are stored" for developers, no code; it links to `docs/images.md` on this branch (point
  it at `main` once merged). Its own PR, reviewed with this one.

### Notes for the later parts

- **Images locally** (Claude, 2026-12-14, a medium decision): R2 doesn't exist yet, so part 8 writes
  the storage interface with a local implementation (files in a git-ignored folder) for development
  and tests. The R2 implementation comes in phase B, once João's accounts exist; swapping it touches
  nothing else.
- **New `activity_log` actions or target types** (church, meeting type, image, consent) need their
  words in LFAE.Client's `activity-labels.ts`: say so in the PR, as `CLAUDE.md` asks.
- **New native hints** may be needed (new id types, reflection in an image library): part 9 runs the
  smoke check, and `NativeHintsTest` covers the session. The church entities are the first with
  lazy `@ManyToOne` and `@OneToMany` reads on a public endpoint: the smoke check must call
  `GET /api/churches` with data, not just an empty list. **Confirmed in 9.3**: it failed, fixed by
  bytecode enhancement.
- **Part 9's docs:** `.env.example` gets `LFAE_IMAGES_BASE_URL` and `LFAE_IMAGES_LOCAL_DIR` (both
  optional; 8.1 set their local values); `CLAUDE.md` gets the churches endpoints and the `Translation` / `Translations` pattern
  for future translated resources (events).

## Client adaptation

Planned with Isaac on 2026-12-24, after `dev-churches` was opened as a PR. **Claude writes every
piece and explains how it works while writing it** (Isaac, 2026-12-24), above all the upload with
the `<canvas>` conversion (C.6): what each step does and why, not only what changed. Same pace as
the API: one piece at a time, Isaac's review, then the commit.

**Decided (Isaac, 2026-12-24):**

- **Countries first, as one complete change** (part 0), before any church work in the client: the
  church form needs the list, and the dashboard's "Languages and countries" page already promises it.
- **The public pages switch to the API in this adaptation** (C.10), not with the deploy: nothing is
  officially published yet, so an empty `/churches` on the deployed preview until phase B is fine.
- **Slugs stay today's ids** (`madrid`, `lisbon`…): they are the public URLs, the events' `churchId`
  and the contact form's `?church=`.

**Part 0: countries** (API and client; scope settled when it starts). Today: `countries` (code only,
6 seeded: DE, ES, FR, GB, IT, PT) and `country_translations`, entities only; the closed
`dev-countries` branch (`cb9d683`) had a first `GET /api/countries`.

Decided (Isaac, 2026-12-24):

- **Endpoints:** public `GET /api/countries?lang=` (the website and the church form); in the
  dashboard, list, add, edit the names and delete.
- **No `active` flag:** a country exists or it doesn't.
- **Only owners change countries**; every signed-in user reads them. The activity target is `country`.
- **Adding:** a searchable select of every ISO country not added yet; picking one fills each active
  language's name from the browser (`Intl.DisplayNames`), and the owner checks them before saving.
  Suggestions come from the browser because the native image only carries the default locale's data.
- **The code is never edited:** churches point to it. A wrong country is deleted and added again.
- **Deleting** is refused (409 `COUNTRY_IN_USE`) while any church uses it, trash included (the
  foreign key is `RESTRICT` anyway; the check gives a clear answer, and the form lists the churches).
- **A language activated later** has no country names: the website shows the default language's
  name (the same fallback as churches), and the edit form suggests the missing one.
- **Branches:** `dev-countries-api` in LFAE.Api from `dev-churches` (its PR targets `dev-churches`
  until PR #4 merges); `dev-dashboard-countries` in LFAE.Client from `main`.

API checks on add and edit:

| Check                                                                   | Answer                                       |
| ----------------------------------------------------------------------- | -------------------------------------------- |
| The code is a real ISO 3166-1 alpha-2 code (`Locale.getISOCountries()`) | 400 `UNKNOWN_COUNTRY_CODE`                   |
| The country isn't added yet                                             | 409 `COUNTRY_EXISTS`                         |
| It has a name in the default language                                   | 400 `COUNTRY_NAME_REQUIRED`                  |
| No other country has that name in that language (case ignored)          | 409 `COUNTRY_NAME_TAKEN`                     |
| No language sent twice; only existing ones (inactive too, as elsewhere) | 400 `DUPLICATE_LANGUAGE`, `UNKNOWN_LANGUAGE` |

Pieces:

| Piece | What                                                                                                                                                                                    | State   |
| ----- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------- |
| 0.1   | Public `GET /api/countries?lang=`: code and name, sorted by name in that language, default-language name where one is missing; `permitAll`                                              | Done    |
| 0.2   | Dashboard reads: `GET /api/dashboard/countries` (every name and how many churches use each, trash included) and `GET /{code}` (names and the churches using it)                         | Done    |
| 0.3   | `POST /api/dashboard/countries` with the checks above; activity `create` on `country`; `GET /available` (codes not added yet)                                                                                                   | Done    |
| 0.4   | `PUT /api/dashboard/countries/{code}`: replaces the names, same checks; no activity line when nothing changed                                                                           | Done    |
| 0.5   | `DELETE /api/dashboard/countries/{code}`: 409 `COUNTRY_IN_USE` (the form lists the churches from `GET /{code}`); activity `delete`                                                                                     | Done    |
| 0.6   | Native: `ControllerJsonHintsTest` covers the new records; the smoke reads `/api/countries`; `CLAUDE.md` and docs; the PR                                                                | Done    |
| 0.7   | Client: `Country` models, `CountryService` (`httpResource` reads, `HttpClient` writes) with specs; the new codes in `ERROR_I18N_KEYS`; `country` in `TARGET_NOUNS` and `ACTIVITY_KINDS` | Done    |
| 0.8   | Client: the countries section on "Languages and countries": each country with its names and churches; delete with a confirmation (owners)                                               | Done    |
| 0.9   | Client: the add and edit dialog (Signal Forms): ISO select with search, names suggested by `Intl.DisplayNames`, the API's errors by field                                               | Done    |
| 0.10  | Client: the checks in its `CLAUDE.md` (AXE, keyboard, 360/768/1280, reduced motion), LFAE.Docs' languages page, the PR                                                                  | Done    |

**The client's pieces** (branch `dev-dashboard-churches` in LFAE.Client, after part 0):

| Piece | What                                                                                                                                                                                                                                                                      | State   |
| ----- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------- |
| C.1   | Models and services (`DashboardChurchService`, `MeetingTypeService`, `ChurchTrashService`; countries come from part 0) on `LanguageService`'s pattern, with specs; the new codes in `ERROR_I18N_KEYS`; `church` and `meeting_type` in `TARGET_NOUNS` and `ACTIVITY_KINDS` | Done    |
| C.2   | Churches list (`/dashboard/churches`): country filter, search, "New church" for owners and editors, the trash link for owners; contributors only read                                                                                                                     | Done    |
| C.3   | The form's basics, on its own page: type, slug with its suggestion, country, city, address, coordinates, translations for each active language (default name required); create, edit, move to the trash                                                                   | Done    |
| C.4   | Meetings in the form (type, weekday, time), creating a new type without leaving it                                                                                                                                                                                        | Done    |
| C.5   | The contact with consent: name, email or phone, the consent, and the "is it another person?" question                                                                                                                                                                     | Done    |
| C.5b  | Warn before leaving the church form with unsaved changes, on the site's links and when closing the tab (Isaac, 2026-12-25; after C.5, once the form is complete)                                                                                                          | Done    |
| C.6   | Photos on a saved church: WebP conversion in the browser (`<canvas>`, width limits), texts per language, reorder with keyboard buttons as well as dragging, delete; `GALLERY_CHANGED` and the 503                                                                         | Done    |
| C.6b  | Photos wait for "Save church" like the rest of the page (Isaac, 2026-12-25), also on a new church; a save bar that stays in view                                                                                                                                          | Done    |
| C.7   | Trash (owners): days left, restore, delete for good with a confirmation                                                                                                                                                                                                   | Done    |
| C.8   | Meeting types page (Settings): editors create; owners rename, replace, delete (`MEETING_TYPE_IN_USE` offers the replacement)                                                                                                                                              | Done    |
| C.9   | A development seed: the 15 churches of today's static data (same slugs) as a script, for local work and later for production                                                                                                                                              | Done    |
| C.9b  | Don't overwrite someone else's changes to a church: the form sends the `version` it opened (`V4_6`), and the API refuses the save if someone has saved it since (`CHURCH_CHANGED`, API and Client). Before publishing the dashboard                                       | Done    |
| C.9c  | Lists reload by themselves when the person comes back to the tab after a while, keeping what is on screen meanwhile. No refresh button (Isaac, 2026-12-25). Never the church form: it would erase what is typed                                                           | Done    |
| C.10  | Public pages on the API: `ChurchService` reads `/api/churches` (slug, meetings, cover); contact form and events by slug; no new street maps ([Maps](#maps)); check SSR's requests                                                                                         | Done    |
| C.11  | Checks from the client's `CLAUDE.md` (AXE, keyboard, 360/768/1280, reduced motion), the client's `CLAUDE.md` (churches wired), LFAE.Docs' dashboard pages, the PRs                                                                                                        | Done    |

Notes for those pieces:

- **Pages reload their list when they open** (C.2, C.7, C.8, and the countries section): the services
  live as long as the app, so a list goes stale when another page changes it (a restored church, a
  country's or a meeting type's church count). `reload()` does nothing while the first load runs.
- **Photos from an iPhone** (C.6): a browser that can't write WebP gets a message asking for Chrome,
  Edge or Firefox on a computer. Safari probably can't (not checked: no device), nor any browser on an
  iPhone. If photos must be uploaded from there, add a small WebP encoder to `PhotoConverterService`.
- **No map library in this adaptation** (Isaac, 2026-12-26): see [Maps](#maps). C.10 keeps the fixed
  street map images of today's churches (by slug); the others have none. The overview map stays inline
  SVG, drawn from the coordinates.
- **Why a `version`, not `updatedAt`** (C.9b): photos move `updatedAt` too, so retrying a save after a
  failed photo would look like someone else's change. Photos follow their own rules (`GALLERY_CHANGED`).
- **The C.9 seed** (`scripts/seed-churches.sql`, run by hand: see README) is not a Flyway migration: the
  tests expect empty church tables. The names and texts are today's site's; the meeting type is
  "Service". CODE is a mission centre. It leaves out CODE's photo, to upload in the dashboard.
- **Churches without an address** (C.10): Gijón, Solares, Castro Urdiales, Modena, Milan and Rome only
  have their city's centre as position, for the overview map. No street map or directions for them.
- **Production has no API until phase B**: the deployed public pages show no churches meanwhile
  (accepted above), and the dashboard can't sign in there anyway.

## `dev-users` progress

Isaac writes or reviews each step with Claude (explain, propose, apply, check, commit), so keep
that pace when resuming: one part at a time, and pause before the next.

| Step                                                                                                       | State            |
| ---------------------------------------------------------------------------------------------------------- | ---------------- |
| 1. Dependencies (security, oauth2-client, session-jdbc, security-test)                                     | Done (`18124bb`) |
| 2. Migrations `V3_0` users, `V3_1` activity log, `V3_2` Spring Session                                     | Done (`d212053`) |
| 3. Login with Google, in five parts (below)                                                                | Done (`7832537`) |
| 4. Sessions (cleanup-cron off, 8 h / 30 days, revoke; the request cache is already off since 3.4)          | Done (`3d0caf7`) |
| 5. First owner from `LFAE_BOOTSTRAP_OWNER_EMAIL`                                                           | Done (`2ff722d`) |
| 6. Endpoints (see the table in [Users and roles](#users-and-roles))                                        | Done (`02d1f7c`) |
| 7. Housekeeping                                                                                            | Done (`7959119`) |
| 8. Tests                                                                                                   | Done (`ffdd574`) |
| 9. Docs (`.env.example`, `CLAUDE.md`, `README`, `LFAE.Docs` pages), then the PR into `dev-api-restructure` | Done (PR #2)     |

Step 3, in parts:

| Part | What                                              | What for                                                                     | State            |
| ---- | ------------------------------------------------- | ---------------------------------------------------------------------------- | ---------------- |
| 3.1  | `Role`, `RoleConverter`, `User`, `UserRepository` | Java reads and writes the `users` table                                      | Done (`d44ac09`) |
| 3.2  | `LfaeUser`, our principal                         | What the session holds: the user's id and role                               | Done (`92d735f`) |
| 3.3  | `ActivityLog` and `LfaeOidcUserService`           | The `sub`/email matching rules, rejections, and logging the login            | Done (`37c0fcb`) |
| 3.4  | `SecurityConfig`                                  | Login routes, `prompt=select_account`, redirects, 401 instead of redirecting | Done (`fa9a0d5`) |
| 3.5  | Google settings                                   | The Google OAuth dev client, real values in `.env`, the `4200`/`8080` host   | Done (`7832537`) |

### Step 4, in parts

| Part | What                                                        | What for                                                                   | State            |
| ---- | ----------------------------------------------------------- | -------------------------------------------------------------------------- | ---------------- |
| 4.1  | `cleanup-cron=-` and `session.timeout=8h`                   | No per-minute query that keeps Neon awake; idle sessions end after 8 hours | Done (`f72fd32`) |
| 4.2  | A filter that refuses sessions older than 30 days           | Spring Session has no absolute limit of its own                            | Done (`a574cf3`) |
| 4.3  | A service that ends all of a user's sessions (by principal) | "Sign out on every device", deactivation and role changes (step 6)         | Done (`3d0caf7`) |

- `./mvnw clean test` after parts 4.1, 4.2 and 4.3: 29 tests, 0 failures.
- **Decided in part 4.2 (2026-12-04):** `security/SessionMaxAgeFilter` (`OncePerRequestFilter`)
  invalidates a session whose `getCreationTime()` is more than 30 days old, and lets the request go
  on without it (protected routes then answer 401). It runs before `SecurityContextHolderFilter`, so
  the signed-in user is never loaded from an expired session. It isn't a bean (Spring Boot would
  register it a second time as a servlet filter): `SecurityConfig` creates it with the `Clock` bean,
  so step 8 can test day 31 with a fixed clock. Spring Session JDBC keeps the creation time when
  signing in changes the session id, so the 30 days count from the start of the Google login.
- **Decided in part 4.3 (2026-12-04):** `services/UserSessionService.endAllSessions(UUID userId)`
  finds the sessions with `FindByIndexNameSessionRepository.findByPrincipalName(userId.toString())`
  and deletes each one. That string must match `LfaeUser.getName()`. Written by Claude at Isaac's
  request.
  - **Spring Session deletes in its own new transaction** (`PROPAGATION_REQUIRES_NEW`, checked in
    `JdbcHttpSessionConfiguration` of spring-session-jdbc 4.1.1): the deletes are committed even if
    the caller's transaction fails afterwards. So in step 6, deactivating a user or changing their
    role **saves the change first and ends the sessions after the commit**: otherwise the person
    could sign in again before the commit and get the old role back in a new session.
  - **How step 6 does it automatically (decided 2026-12-04):** only `UserService` changes a user's
    role or active flag, or unlinks their Google account (controllers never call `setRole` and the
    like). Those methods publish a `UserAccessChanged(userId)` event, and a
    `@TransactionalEventListener(phase = AFTER_COMMIT)` calls `endAllSessions`. Spring runs the
    listener only if the commit succeeds, so the order above holds by itself, and a failed change
    leaves the sessions alone. "Sign out on every device" changes nothing in `users`, so its
    endpoint calls `endAllSessions` directly.
  - **One `SELECT` plus one `DELETE` per session, kept on purpose (2026-12-04):** a single
    `DELETE FROM spring_session WHERE principal_name = ?` would be one query, but it would rely on
    Spring Session's table, which is an internal detail. A user has one session per device and this
    runs a few times a month, so the difference is a few milliseconds.

### Step 5, in parts

| Part | What                                                                           | State            |
| ---- | ------------------------------------------------------------------------------ | ---------------- |
| 5.1  | `lfae.bootstrap-owner-email` (empty allowed) and `UserRepository.existsByRole` | Done (`0910e37`) |
| 5.2  | `ActivityLog.userCreated(...)`: the log line for the new owner                 | Done (`443c6a9`) |
| 5.3  | `config/BootstrapOwner`, an `ApplicationRunner` run at startup                 | Done (`2ff722d`) |

Part 5.3 followed a proposal of 2026-12-04 that missed the decisions of 2026-12-02
(["First owner, in detail"](#users-and-roles)). **Isaac chose those of 12-02 on 2026-12-05**, and
part 6.0.4 applied them. What `BootstrapOwner` does now:

- An owner exists (active or not) → nothing.
- No owner and no email → a warning in the log (nobody can add or manage users), the API starts.
- The email is trimmed and lowercased. Not a valid email (nothing before or after the `@`, two `@`)
  or too long for the columns (254 for the email, 100 for the part before the `@`) → the API
  doesn't start (`IllegalStateException`): it's a configuration mistake, better seen at once.
- No user with that email → creates it: role `owner`, `display_name` = the part before the `@`
  (Google gives us no name; editable in step 6), `created_by` empty (the system), and an
  `activity_log` `create` line with `user_id` empty and the new user as target.
- A user with that email (e.g. a backup restored without any owner) → it becomes an active owner:
  `role_change` logged, plus `activate` if it was inactive; `updated_at` = now and `updated_by`
  empty (an edit by the system, unlike a login).
- Two instances starting at once: the loser's `saveAndFlush` hits `uq_users_email`; it finds the
  owner the other created and starts normally. That's why it uses a `TransactionTemplate` and not
  `@Transactional`: the exception can only be caught once the failed transaction is rolled back.
- The log shows the user id, never the email.
- Checked on a scratch database (2026-12-05), 6.0.4: create (email in mixed case and with spaces),
  second start (nothing), empty email (warning), five invalid values including a 120-character one
  (startup stopped, no rows), an inactive editor with the email in another case (promoted,
  `role_change` and `activate` logged), and the race, forced with a trigger that delays inserts by
  3 s (both instances started, one owner, one `create` line). No email in any log.
- `@SpringBootTest` tests run it too (`contextLoads`), so with the email in `.env` the first test
  run on a fresh database creates you as owner. `@DataJpaTest` tests don't run it.

### Step 6, in parts

Proposed on 2026-12-05, in order of difficulty: each part uses what the previous ones built.

| Part | What                                                           | State                        |
| ---- | -------------------------------------------------------------- | ---------------------------- |
| 6.0  | The review's fixes (below)                                     | Done (`ba0ff13`)             |
| 6.1  | `GET /api/me`                                                  | Done (`d5c768e`), by Isaac   |
| 6.2  | `POST /api/logout` and `POST /api/me/sessions/revoke`          | Done (`416f76e`), by Isaac   |
| 6.3  | `GET /api/dashboard/users` and `GET /api/dashboard/users/{id}` | Done (`b23887a`), with Isaac |
| 6.4  | `POST /api/dashboard/users`                                    | Done (`2f2509c`), with Isaac |
| 6.5  | `PATCH /api/dashboard/users/{id}`, `UserAccessChanged`         | Done (`33ccc3e`), by Claude  |
| 6.6  | Ending another user's sessions, unlinking Google               | Done (`206b0a1`), by Claude  |
| 6.7  | `GET /api/dashboard/activity`                                  | Done (`02d1f7c`), by Claude  |
| 6.8  | What step 6 left open: CSRF code, no IP or Google token kept   | Done (`1cbbdd4`), by Claude  |

Decided in part 6.1 (2026-12-06):

- **Roles are lowercase in JSON**, both ways (`"role": "owner"`): `@JsonValue` on `Role.dbValue()`,
  the same value the database stores. Jackson also uses it to read requests, so `"EDITOR"` or an
  unknown role is a 400.
- `GET /api/me` reads everything from `users` (`UserService.findMe`), not from the session's
  `LfaeUser`, which only has the id and role. Rule: `.requestMatchers(GET, "/api/me").authenticated()`.
- Checked by Isaac with a real Google login through `localhost:4200`: his own JSON with
  `"role": "owner"`; 401 without a session. A 403 seen on the way was an API started before the
  code was saved (Java doesn't reload it): restarting the API keeps the session (it's in the
  database).

Decided in part 6.2 (2026-12-08):

- **`POST /api/logout` is Spring's `LogoutFilter`, configured** (`http.logout(...)`): no
  controller and no rule in `authorizeHttpRequests`, because the filter answers before
  `AuthorizationFilter`. 204 (`HttpStatusReturningLogoutSuccessHandler`), also without a session.
  CSRF makes it POST-only. The old `POST /logout` is gone.
- **`LogoutActivityHandler`** logs `logout`. Spring runs added handlers before its own, which
  deletes the session, so the user is still known. Not a bean, like the two filters.
- **`POST /api/me/sessions/revoke`**: `UserService.revokeAllSessions` saves `sessions_revoke`
  (actor and target both the user; in 6.6 an owner is the actor) **before** `endAllSessions`,
  which commits on its own (`REQUIRES_NEW`): a failure can't end sessions without a record. The
  controller then calls `invalidate()` so the response expires the `SESSION` cookie.
- Checked by Isaac with real logins through `localhost:4200`: logout → 204, then `/api/me` 401,
  `logout` logged; revoke in a normal and a private window → 401 in both, `sessions_revoke`
  logged, no session of his left. A first 403 was CSRF: the page hadn't called `/api` yet, so the
  `XSRF-TOKEN` cookie didn't exist (any `/api` response sets it). 29 tests, 0 failures.

Decided in part 6.3 (2026-12-10; Isaac wrote the DTO, the query and the rule, Claude the service
and the controller):

- **`UserResponse`**, not `MeResponse`: "what an owner knows about each user" grows apart from "who
  am I". Fields: `id`, `email`, `displayName`, `role`, `active`, `linkedToGoogle`, `lastLoginAt`
  (null until the first sign-in), `createdAt`. No `createdBy`/`updatedBy`: bare ids mean nothing
  on the page; add them with the person's name if they are ever needed.
- **Order** from the method name, no query written: `findAllByOrderByActiveDescDisplayNameAsc`.
- **`DashboardUserController`** on `/api/dashboard/users`, apart from `MeController` (every role):
  6.4–6.6 add their writes to it. Rule:
  `.requestMatchers(GET, "/api/dashboard/users", "/api/dashboard/users/*").hasRole("OWNER")`.
  An unknown id is a 404 (`ResourceNotFoundException`); one that isn't a UUID is a 400
  (`ResponseEntityExceptionHandler` handles the type mismatch).

Decided in part 6.4 (2026-12-10; Isaac wrote `CreateUserRequest`, Claude the rest):

- **`CreateUserRequest`** (`email`, `displayName`, `role`), its own input DTO: `id`, `active` and
  the dates are the API's, so a client can't send them. Bean Validation (`@NotBlank`, `@Email`,
  `@Size` matching the columns, `@NotNull`) gives a 400 `VALIDATION_ERROR` before the controller.
  The record's compact constructor trims `email` and `displayName` first: Isaac's test showed
  `@Email` refusing `"ana@example.com "` (400 instead of the expected 409).
  An unknown role (`"admin"`, `"EDITOR"`) is a 400 from Jackson with the generic code `BAD_REQUEST` (see part 6.8).
- **Taken email → 409 `USER_EMAIL_TAKEN`** (new `ConflictException`). Checked with
  `existsByEmail(user.getEmail())`, after `User.setEmail` has trimmed and lowercased it, so any
  spelling of the same email counts. The message never holds the email (it's logged). Two owners
  adding the same email at once: the second hits `uq_users_email`, a 409
  `DATA_INTEGRITY_VIOLATION`. Rare enough to leave like that.
- `UserService.create` takes the time once (`created_at`, `updated_at` and the log line match),
  records the owner in `created_by`/`updated_by` and logs `create` (`ActivityLog.userCreated`).
  The controller answers 201 with `Location: /api/dashboard/users/{id}` and the `UserResponse`.
- Rule: `.requestMatchers(POST, "/api/dashboard/users").hasRole("OWNER")`.

Decided in part 6.5 (2026-12-10; Isaac asked Claude to write all of it):

- **A role change doesn't end sessions** (Isaac confirmed the 6.0.5 proposal): `CurrentUserFilter`
  applies the new role on the next request, and a promoted editor isn't signed out. **A
  deactivation does**, to delete the rows at once.
- **`UpdateUserRequest`**: every field optional, `null` = no change (`displayName`, `email`, `role`,
  `active` as `Boolean`). Trimmed in the compact constructor; `@Size(min = 1, …)` refuses a blank
  value while letting `null` through. A field equal to the stored value is no change either: `{}`
  or the same values give a 200 with nothing saved or logged.
- **Rules, each a 409 that saves nothing:** `EMAIL_MANAGED_BY_GOOGLE` (email edited after the first
  login), `USER_EMAIL_TAKEN`, `OWNER_ROLE_IS_PERMANENT`, `CANNOT_DEACTIVATE_SELF`,
  `LAST_ACTIVE_OWNER`.
- **The new email is compared with `User.normalizeEmail` before the entity changes.** Setting it
  first would make Hibernate flush it before `existsByEmail` (auto flush before a query on the same
  table), and a taken email would fail on `uq_users_email` instead of giving our 409.
- **Last active owner:** `findByRoleAndActiveTrue(OWNER)` with `@Lock(PESSIMISTIC_WRITE)`
  (`SELECT … FOR UPDATE`) before counting. A concurrent deactivation waits for the first one's
  commit, then PostgreSQL re-checks `active` on the rows it waited for, so it counts one.
- **`UserAccessChanged(userId)`**, published by `UserService.update` on a deactivation;
  `UserAccessChangedListener` (`@TransactionalEventListener(AFTER_COMMIT)`) calls
  `endAllSessions`. Part 6.6 publishes it again for unlinking Google.
- **Log lines:** `update` (name and/or email, one line), `role_change`, `deactivate`, `activate`,
  with the name as it is after the change. New factories `userUpdated` and `userDeactivated`.
- **Checked on a scratch database** (`lfae_check`, dropped afterwards; a throwaway copy with a test
  login): linked email → 409 and the name sent with it not saved; taken email in other case → 409;
  free email → 200 stored lowercase; blank name → 400; role `admin` → 400; contributor → editor →
  200 and their session still works; owner → editor → 409; deactivating self → 409; editor calling
  it → 403; deactivating an editor → 200, their 2 sessions deleted, 401 next; reactivating → 200;
  `{}` → 200; unknown id → 404; deactivated owner → 401, and a new login stays 401. **Race:** with a
  3-second trigger on `UPDATE users`, two owners deactivating each other → one 200, the other 409
  `LAST_ACTIVE_OWNER`, one active owner left. 29 tests, 0 failures. Isaac checked it with a real
  login on his "Prueba" user.

Decided in part 6.6 (2026-12-10; Isaac asked Claude to write all of it):

- **`POST /api/dashboard/users/{id}/sessions/revoke`** reuses `UserService.revokeAllSessions`, which
  now takes `(actorId, userId)`; `/api/me/sessions/revoke` passes its own id twice. It changes
  nothing in `users`, so it calls `endAllSessions` directly (log line first, as in 6.2). The user
  stays active and can sign in again.
- **`POST /api/dashboard/users/{id}/google/unlink`** (`UserService.unlinkGoogle`): empties
  `google_subject`, sets `updated_*`, logs `google_unlink` (new factory `googleUnlinked`) and
  publishes `UserAccessChanged`, so the 6.5 listener ends the sessions after the commit. Not linked
  → 204 with nothing changed or logged. Once unlinked, the email can be edited again (no more
  `EMAIL_MANAGED_BY_GOOGLE`).
- **Both allowed on oneself** (Isaac, 2026-12-10): neither can leave the site without an owner. The
  dashboard revoke on oneself doesn't expire this browser's cookie (`/api/me/sessions/revoke`
  does); the client should use the `/api/me` one for "sign out everywhere".
- Both 204, unknown id → 404. One rule:
  `.requestMatchers(POST, "/api/dashboard/users/*/sessions/revoke", "/api/dashboard/users/*/google/unlink").hasRole("OWNER")`.
- **Checked on a scratch database** (same throwaway setup as 6.5): editor calling revoke → 403;
  owner revokes a contributor → 204, their session deleted, 401 next, still active; unknown id →
  404; linked user's email edit → 409, unlink → 204, both their sessions deleted, 401 next,
  `google_subject` empty, then the email edit → 200; unlinking again and unlinking a never-linked
  user → 204 with no log line; an owner revoking their own sessions → 204, both deleted. Log: one
  `google_unlink`, two `sessions_revoke` (one on another user, one on oneself). 29 tests, 0
  failures. Isaac checked it with a real login (unlinking himself, then signing in again).

Decided in part 6.7 (2026-12-10; Isaac asked Claude to write all of it):

- **`GET /api/dashboard/activity`** (`DashboardActivityController` → `ActivityLogService.find`),
  owners only. Optional `userId`, `targetType`, `action`, `from` (included), `to` (excluded, ISO
  instants); `page` from 0, `size` 50 by default, 1–100 (`@Min`/`@Max` on the parameters: a 400
  `BAD_REQUEST`, like a bad UUID or date). Newest first, `id` breaking ties.
- **Filters as a `Specification`** (`ActivityLogRepository` also extends
  `JpaSpecificationExecutor`): one condition per filter sent. **Spring Data 4's `and()` refuses
  `null`** (the scratch run caught a 500): a filter not sent is `Specification.unrestricted()`.
- **`PageResponse<T>`** (`content`, `page`, `size`, `totalElements`, `totalPages`), with
  `PageResponse.of(page, mapper)`; reusable for churches and events.
- **`ActivityLogResponse`**: `id`, `occurredAt`, `userId`, `userDisplayName` (current name, read
  with one `findAllById` per page; null for the system and refused sign-ins), `action`,
  `attemptedEmail` and `reason` (only on `login_rejected`), `targetType`, `targetId`, `targetName`
  (the name at that moment).
- **Lowercase actions and reasons:** `@JsonValue` on `dbValue()` of `ActivityAction` and
  `LoginRejectionReason`, like `Role`. `?action=role_change` needs
  `config/ActivityActionParamConverter` (checked: without it, a 400); `ROLE_CHANGE` also works,
  through Spring's own enum conversion. An unknown action is a 400.
- **Checked on a scratch database** (same throwaway setup): editor → 403; no session → 401; all
  lines newest first with the system's `create` line (no name) and the renamed owner's current
  name, while `targetName` kept the old one; `action=login_rejected` → the line with
  `attemptedEmail` and `reason: "not_registered"`; `action=foo` → 400; `userId` → only theirs;
  `targetType=user` → the two user lines; `from`/`to` → `to` excluded; `size=2&page=1` → the 3rd
  and 4th lines, `totalPages: 3`; `size=101`, `page=-1`, `from=yesterday`, `userId=abc` → 400.
  29 tests, 0 failures.

Decided in part 6.8 (2026-12-10; what step 6 had left open, found when Isaac asked for every
decision to be written down; Claude wrote all of it):

- **`CSRF_TOKEN_INVALID` (403)** for a missing or wrong `X-XSRF-TOKEN`: its own
  `@ExceptionHandler(CsrfException.class)`, more specific than the `AccessDeniedException` one, so a
  role that doesn't allow the action is still `ACCESS_DENIED`. The client can reload the token and
  retry instead of saying "no permission". Logs the exception type only (the message holds the
  token). Checked: no header → `CSRF_TOKEN_INVALID` (`MissingCsrfTokenException`), wrong one →
  same (`InvalidCsrfTokenException`), matching → 204.
- **No `WebAuthenticationDetails` in the session**: `oauth2Login(...).authenticationDetailsSource(request -> null)`.
  Before it, Isaac's real session (checked in `spring_session_attributes` on 2026-12-10) stored
  `WebAuthenticationDetails` with his `remoteAddress`. After it, his new login (21:03) stored
  neither: `SPRING_SECURITY_CONTEXT` holds only the `LfaeUser`.
- **Google's access token isn't kept**: `oauth2Login(...).authorizedClientRepository(new NoOpAuthorizedClientRepository())`.
  The default kept one `OAuth2AuthorizedClient` per sign-in in an in-memory map that only grows;
  we never call Google after the login.
- **Error codes: the plan changes, not the code.** The 400s Spring raises itself (an unknown enum
  in a JSON body, a parameter out of range or that doesn't convert) already carry
  `code: "BAD_REQUEST"` (`handleExceptionInternal`). (Corrected in step 9: the client knows the
  code, in `KnownErrorCode`, and derives it from a 400 itself, but `ERROR_I18N_KEYS` has no entry
  for it yet, so it's in the PR's list.) An unknown
  user stays a 404 `RESOURCE_NOT_FOUND`, the same as an unknown language, also mapped already; the
  `USER_NOT_FOUND` of 2026-12-02 is dropped. They come from bugs in the client, not from what a
  person types in a form, so a generic message is enough.
- **New code for the client** (step 9's PR lists it): `CSRF_TOKEN_INVALID`.

### Step 6, part 6.0: fixes from the review (2026-12-05)

Two subagents reviewed and tested steps 1–5 without context (2026-12-05): no auth bypass, open
redirect or secret found; everything testable from outside behaved as designed (the real Google
round trip couldn't be tested). Isaac chose to fix these before the endpoints:

| Part  | What                                                                                                                                                                                                                    | Why                                                                                                                                                                | State            |
| ----- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------- |
| 6.0.1 | No personal data in logs: `logServerErrorDetail=false` in the JDBC URL; `GlobalExceptionHandler` logs the exception type, not its message, for 401/403                                                                  | pgjdbc puts the duplicated value in the error (`Key (email)=(…)`); `InvalidCsrfTokenException`'s message holds the token                                           | Done (`f62fd53`) |
| 6.0.2 | `LfaeOidcUserService` wraps any non-authentication exception in `InternalAuthenticationServiceException`                                                                                                                | Spring only sends `AuthenticationException`s to the failure handler: a database error during the login showed a raw 500 instead of `?error=failed`                 | Done (`5b58820`) |
| 6.0.3 | The session created before signing in (it holds Google's `state`) lives about 10 minutes, and gets the 8 hours back on success                                                                                          | Each `GET /api/oauth2/authorization/google` created an 8-hour `spring_session` row: 200 rows in 19 s with `curl`, nothing removes them before step 7               | Done (`4546310`) |
| 6.0.4 | `BootstrapOwner` as decided on 2026-12-02: an existing email becomes an active owner (`role_change` logged); an invalid or too long email stops the startup; the second of two instances ignores the error; logs the id | Isaac's choice. Today a 120-character email crashes the startup by accident, and the race logs the email                                                           | Done (`20716a1`) |
| 6.0.5 | A filter reads `role` and `active` from `users` on every signed-in request: missing or inactive ends the session, a changed role applies at once                                                                        | A login racing a deactivation saves its session after `endAllSessions` ran, keeping access for up to 30 days. One indexed query on a database that's already awake | Done (`ba0ff13`) |

- **6.0.3, how and what was checked:** `security/ShortLivedAuthorizationRequestRepository` wraps
  Spring's `HttpSessionOAuth2AuthorizationRequestRepository` (a final class) and sets 10 minutes
  only on a session the request created (`isNew()`), so a signed-in user who starts a login and
  gives up keeps their 8 hours. The success handler sets `server.servlet.session.timeout` back.
  Checked on a scratch database: a new visitor's row has `MAX_INACTIVE_INTERVAL` 600, a second click
  reuses the same row, and an existing 8-hour session stays at 28800. **Checked by hand on
  2026-12-06:** after Isaac's real Google login, his row is back at 28800.

**Decided with 6.0.5 (2026-12-05):** the role in `LfaeUser` becomes a cache that the filter
corrects, so a role change no longer needs to end sessions to apply. Confirmed by Isaac in part
6.5: a role change doesn't end sessions (a promoted editor isn't signed out); deactivating and
unlinking Google still do, to delete the rows at once.

- **6.0.5, how and what was checked (2026-12-06):** `security/CurrentUserFilter` (not a bean,
  created in `SecurityConfig` with `UserRepository`) runs just before `AnonymousAuthenticationFilter`,
  after the user is loaded from the session and before the route rules. For an `LfaeUser` it reads
  `users` by id: missing or inactive → `invalidate()` and an empty context (anonymous, so 401 on
  private routes); a different role → an `UsernamePasswordAuthenticationToken` with the current role,
  for that request only (the session isn't rewritten; the next request corrects it again). Visitors
  cost no query. Checked with a throwaway copy that puts an `LfaeUser` in a real JDBC session, on a
  scratch database: owner 204; `users` changed to editor → 403 on the next request; back to owner →
  204; session says editor but `users` owner → 204; deactivated → 401 and its `spring_session` row
  deleted; deleted from `users` → 401 and row deleted; visitors create no rows. 29 tests, 0 failures.

Noted for later:

- ~~Left over from step 6~~: the CSRF error code, no `WebAuthenticationDetails` and no in-memory
  authorized clients. **Done in part 6.8.**
- ~~Step 8: an automated test that a deactivation and a Google unlink really delete the
  sessions~~: **done in part 8.6** (`SessionIntegrationTest`).
- ~~Error codes that don't match the plan~~: **decided in part 6.8** (the plan changes, not the
  code).
- **`dev-deploy`:** serialization hints for everything stored in the session (`OAuth2AuthenticationToken`,
  `OAuth2AuthorizationRequest`, `LfaeUser`, `Role`…), or nobody can sign in on the native image;
  trust `X-Forwarded-*` only from the Worker; `?logServerErrorDetail=false` on the Neon JDBC URL too (6.0.1); rate-limit `/api/oauth2/authorization/*` at the Worker.
- **Minor:** an unknown provider (`/api/oauth2/authorization/github`) answers a 500 that isn't a
  ProblemDetail; `BootstrapOwner`'s "nobody can sign in" warning is wrong when non-owners exist; the
  30 days count from the first session even if the person signs in again in the same browser.
- ~~Changing a language isn't logged~~ (found in step 9): **fixed the same day** (`7121f37`, see
  "Step 9, done").

### Step 7, done (2026-12-10; Isaac asked Claude to write all of it)

Built as proposed under "Housekeeping, in detail" (`7959119`):

- `controllers/InternalController` (`/api/internal`, for machines, not people) checks the token
  itself; `services/HousekeepingService.run()` runs the two jobs; `models/dto/HousekeepingResult`;
  `ActivityLogRepository.deleteOlderThan(Instant)`; `lfae.housekeeping-token` in
  `application.properties`. In `SecurityConfig` the path is a `HOUSEKEEPING_URI` constant, used by
  the `permitAll()` rule and by `csrf.ignoringRequestMatchers`.
- **A wrong token is a `BadCredentialsException`**, so the existing 401 handler answers
  (`UNAUTHORIZED`). No token configured → `ResponseStatusException(NOT_FOUND)` (`NOT_FOUND`).
- A `GET` on the path is still refused (`denyAll`, 401 with no session): only `POST` is open.
- **Checked on a scratch database:** an 11-character token → the API doesn't start ("must be at
  least 32 characters"); no header, a wrong token, the token without `Bearer ` → 401; the right
  token, without CSRF header or cookie → 200. Sessions expired a minute and a second ago deleted,
  one expiring in 10 minutes kept; activity lines 3 years and 2 years + 1 day old deleted, 2 years
  − 1 day and 1 year kept; a second call → `{"activityLinesDeleted":0,"sessionsDeleted":0}`. No
  token configured → 404, even with a header. The token and the emails never appear in the log
  (only the counts).
- Isaac's `.env` doesn't have `LFAE_HOUSEKEEPING_TOKEN` yet: without it the endpoint is off (404).
  He adds it himself to try it.

### Step 8, in parts

| Part | What                                                                                                              | State            |
| ---- | ----------------------------------------------------------------------------------------------------------------- | ---------------- |
| 8.1  | Test base: the `lfae_test` database and `@WithLfaeUser`                                                           | Done (`6f027d1`) |
| 8.2  | One table-driven security test: every endpoint × no session, contributor, editor, owner; CSRF; housekeeping token | Done (`b887e56`) |
| 8.3  | Login rules: `LoginService` against `lfae_test`, `LfaeOidcUserService` with Mockito                               | Done (`b939c37`) |
| 8.4  | `UserService` rules: every 409 and the activity lines                                                             | Done (`20b5bcd`) |
| 8.5  | Repositories: the `V3` constraints (and the `V3_3` fix) and the housekeeping deletes                              | Done (`ffdd574`) |
| 8.6  | Spring Session integration: deactivation and unlink delete sessions, visitors create none, 30 days                | Done (`a8eb0ec`) |

Decided in part 8.1 (2026-12-10; Isaac asked Claude to write all of it):

- **Tests use their own database, `lfae_test`**, in the same container, never `lfae`: the tests of
  8.6 must commit (Spring Session and the `AFTER_COMMIT` listener only act after a commit), and
  would leave users and sessions in Isaac's data. Flyway builds it on the first test run.
- **How it's chosen:** `src/test/resources/config/application.properties`. Spring Boot reads
  `config/` after the classpath root, so its keys win over `src/main/resources/application.properties`
  and the rest are kept; it applies to every test, in Maven and in the IDE, with no profile to
  remember. It also sets placeholder Google values (tests need only `DB_PASSWORD` from `.env`), no
  bootstrap owner, `show-sql` off and a fixed housekeeping token for 8.2.
- **Creating it:** `docker/initdb/01-test-database.sql`, mounted in `docker-compose.yml` on
  `/docker-entrypoint-initdb.d`, runs only on a new volume (so `docker compose down -v` in "Local
  setup after pulling this branch" creates it too). On an existing volume, once:
  `docker exec lfae-db psql -U lfae_admin -d lfae -c "CREATE DATABASE lfae_test OWNER lfae_admin"`
  (done on Isaac's machine on 2026-12-10).
- **`@WithLfaeUser(role = …)`** (`support/`, default `EDITOR`) saves a real user
  (`<role>-<uuid>@example.com`, "Test <role>") and signs in with the same
  `OAuth2AuthenticationToken(LfaeUser)` a real login creates. A mock user wouldn't do: controllers
  read an `LfaeUser`, and `CurrentUserFilter` needs the row. The test must be `@Transactional` so
  the row is rolled back; the factory throws "@WithLfaeUser needs a @Transactional test" otherwise
  (checked by removing it: all 4 tests failed with that message).
- **Checked:** 33 tests, 0 failures (`WithLfaeUserTest`: none → 401, default editor → `/api/me`
  says editor, owner → 200 on the users list, contributor → 403 `ACCESS_DENIED`, so the filter
  found the row). Afterwards `lfae_test` had no users, sessions or activity lines, and `lfae`'s
  counts were unchanged.

Decided in part 8.2 (2026-12-10; Isaac asked Claude to write all of it):

- **`security/SecurityRulesTest`**: one `ENDPOINTS` table (method, pattern as the controller
  declares it, and `PUBLIC`, `SIGNED_IN`, `OWNER` or `NOBODY`), run against each caller (nobody,
  contributor, editor, owner): 64 cases. Refused → 401 `UNAUTHORIZED` or 403 `ACCESS_DENIED`;
  allowed → anything but 401, 403 or a 5xx (ids that don't exist, so a 404 or 400 is fine).
  `NOBODY` rows check the final `denyAll()`: `DELETE` on a user, `GET` on housekeeping, unknown
  paths.
- **`everyEndpointIsInTheTable`** reads every `/api/` mapping from `RequestMappingHandlerMapping`
  and compares it with the table: **adding an endpoint means adding its row**, or the build fails.
- Users come from `TestUsers.save(...)` (also used by `@WithLfaeUser`), one per role in
  `@BeforeEach`, and sign in with `SecurityMockMvcRequestPostProcessors.authentication(...)`: a
  parameterized test can't change its annotation per case.
- Also: a write without a CSRF token, or with a wrong one → `CSRF_TOKEN_INVALID`; sign-out → 204
  signed in or not, 403 without CSRF; housekeeping → 401 without a token, with a wrong one or with
  `Bearer ` missing, 401 for an owner's session without the token, 200 with it and no CSRF; the
  Google sign-in link redirects anyone.
- **Spring Session's rows survive the rollback** (it commits in a transaction of its own): 36 were
  left in `lfae_test` after one run. Tests that use MockMvc delete them in an `@AfterTransaction`
  method (`DELETE FROM spring_session`, only ever in `lfae_test`).
- **Checked that it catches mistakes:** with `PATCH /api/dashboard/users/*` changed to
  `authenticated()`, 2 cases failed (editor and contributor got 404 instead of 403); with the
  activity row removed from the table, `everyEndpointIsInTheTable` failed. Both restored. 103
  tests, 0 failures; `lfae_test` empty afterwards.

Decided in part 8.4 (2026-12-10; Isaac asked Claude to write all of it):

- **`services/UserServiceTest`**: `@SpringBootTest` + `@Transactional` against `lfae_test`,
  calling `UserService` directly, not Mockito: the unique email and Hibernate's flush before
  queries (the trap of part 6.5) only show up with a real database. 22 tests: create (email
  normalized, `create` line; a taken email in another case → `USER_EMAIL_TAKEN`), the list order,
  unknown ids → `ResourceNotFoundException`, renaming (`updated_by`/`updated_at`), same values →
  nothing changed or logged, fixing the email before the first sign-in, every 409, an inactive owner
  not counting as "another owner", several changes → one line each with the new name, unlink (and
  not linked → nothing), revoke.
- **Events, not sessions:** each test rolls back, so the `AFTER_COMMIT` listener never runs.
  `@RecordApplicationEvents` checks `UserAccessChanged` is published on deactivation and unlink
  only (not on a role change or activation). `UserSessionService` is a `@MockitoBean` (its deletes
  commit on their own); 8.6 checks with real sessions.
- The tests expect `activity_log` empty at the start: tests that commit (8.6) must clean up after
  themselves.
- **Not covered:** the race between two owners deactivating each other (the row lock); it needs
  two threads and was checked by hand in 6.5.
- **Checked that it catches mistakes:** setting the email before `existsByEmail` → 2 failures
  (the constraint error, and fixing an email finding itself "taken"); no self-deactivation check →
  1; no event on deactivation → 1. All restored; 125 tests, 0 failures; `lfae_test` empty.

Decided in part 8.6 (2026-12-10; Isaac asked Claude to write all of it):

- **`security/SessionIntegrationTest`**: real rows in `spring_session`. **Not `@Transactional`**:
  the `AFTER_COMMIT` listener and Spring Session only act after a commit. Each test commits, and
  `@BeforeEach`/`@AfterEach` empty `spring_session`, `activity_log` and `users`, **after checking
  `current_database()` is `lfae_test`** (otherwise it fails without deleting anything).
- A session is saved the way a Google sign-in leaves it (`SPRING_SECURITY_CONTEXT` with an
  `OAuth2AuthenticationToken(LfaeUser)`, through `FindByIndexNameSessionRepository`, so
  `PRINCIPAL_NAME` is indexed), and requests send its `SESSION` cookie (the id in Base64).
- 10 tests: a saved session signs in; deactivating, unlinking Google and an owner revoking delete
  every session of that user and nobody else's; signing out everywhere deletes your own; a role
  change keeps the session and applies on the next request (editor → owner: 403, then 200); a user
  deactivated by hand in the database → 401 and the row deleted (`CurrentUserFilter`); 30 days + 1
  minute → 401 and deleted, 30 days − 1 minute → 200; visitors (`/api/languages`, `/api/me`, a
  dashboard route, sign-out) create no row.
- **A trap of spring-security-test:** its `csrf()` post-processor replaces the app's CSRF store
  (the `XSRF-TOKEN` cookie) with one kept **in the session**, for the rest of the Spring context's
  life. In the full run, `SecurityRulesTest` (same context) made every visitor request after it
  create a session: 3 rows instead of 0. Fixes: this test sends CSRF as Angular does (reads the
  `XSRF-TOKEN` cookie, sends it back in `X-XSRF-TOKEN`), and `SecurityRulesTest` is
  `@DirtiesContext`, so its changed context is thrown away. **A new test class that uses `csrf()`
  needs `@DirtiesContext` too.** The app itself was never affected (checked by hand in 6.0.3).
- **Checked that it catches mistakes:** the listener not ending sessions → 2 failures (deactivate,
  unlink); no 30-day `invalidate()` → 1; `getSession(true)` in `SessionMaxAgeFilter` → 1 (visitors).
  All restored; 135 tests, 0 failures; `lfae_test` empty afterwards, `lfae` unchanged.

Decided in part 8.3 (2026-12-10; Isaac asked Claude to write all of it, instead of writing it
himself as proposed):

- **Two classes, split where Google's data stops.** `services/LoginServiceTest` runs the rules
  against `lfae_test` (`@SpringBootTest` + `@Transactional`, like 8.4), since they read and write
  `users` and `activity_log`. `security/LfaeOidcUserServiceTest` is plain Mockito: it builds the
  `OidcUserRequest` Spring would hand over (an ID token with made-up claims, Google's registration
  from `CommonOAuth2Provider`) and mocks `LoginService`. Google is never called.
- **`LoginServiceTest`, 13 tests:** first sign-in links by verified email (Google's case and spaces
  ignored; `last_login_at` set; one `login` line with the user and no email); unverified email →
  `email_unverified` and not linked; no email → `email_unverified` with no attempted email; unknown
  → `not_registered`; email linked to another `sub` → `account_mismatch`, the link kept;
  deactivated, by email (not linked) or by `sub` (`last_login_at` untouched) → `deactivated`; once
  linked, the `sub` alone is enough (even with an unverified email); an email changed at Google is
  followed if verified and free, kept otherwise (still signed in); the role comes from `users`.
  Every refusal: one `login_rejected` line with the normalized email tried and no user.
- **`LfaeOidcUserServiceTest`, 4 tests:** accepted → an `LfaeUser` with no claims; refused → only
  `no_access`; a missing `email_verified` claim → `false`; a database error →
  `InternalAuthenticationServiceException` (so `?error=failed`, part 6.0.2).
- **Checked that it catches mistakes:** linking with an unverified email → 1 failure; no
  `account_mismatch` check → 1; following an email another user has → 1 (the unique constraint);
  a missing `email_verified` counted as verified → 1. All restored; 152 tests, 0 failures;
  `lfae_test` empty afterwards.

Decided in part 8.5 (2026-12-10; Isaac asked Claude to write all of it, instead of writing it
himself as proposed):

- **`repositories/UserAndActivityConstraintsTest`** (`@DataJpaTest` against `lfae_test`, like
  `LanguageTranslationRepositoryTest`; each test rolls back). Rows go in with **plain SQL**
  (`JdbcClient`), not through the entities: `User.setEmail` lowercases the email, so an insert
  through it could never show a missing lowercase check. Each test expects a
  `DataIntegrityViolationException` naming the constraint (the name stays in the message with
  `logServerErrorDetail=false`; only the values go). One violation per test: PostgreSQL refuses
  anything else in a transaction after an error. 18 tests: `users` (lowercase and unique email,
  unique `google_subject` but several `NULL`s, non-blank name, known lowercase role, `created_by`
  must exist), `activity_log` (known action, reason only and always on `login_rejected`,
  attempted email only there, target all-or-nothing, `user_id` must exist), and the repository
  lookups the rules use (`findByRoleAndActiveTrue` skipping inactive owners, by email, by `sub`).
- **The tests found a real gap: `V3_3__require_reason_on_rejected_logins.sql`** (`3b1f3da`).
  `chk_activity_reason` accepted a `login_rejected` line with **no** reason: with `reason` `NULL`,
  `reason IN (...)` is unknown rather than false, and a `CHECK` only refuses false. V3_3 drops and
  recreates it with `reason IS NOT NULL`. A new migration, not an edit of V3_1: Isaac's `lfae`
  already applied V3_1, and Flyway refuses a changed checksum. The API always set a reason, and
  Isaac's `lfae` had no such line (checked), so his next start applies it cleanly. The other
  checks have no such hole: their columns are `NOT NULL`, or they only use `IS NULL` tests.
- **`services/HousekeepingServiceTest`** (`@SpringBootTest` + `@Transactional`; the service's
  `TransactionTemplate` joins the test's, so everything rolls back). 4 tests, with rows on both
  sides of each limit: lines 2 years + 1 day and + 5 minutes old deleted, − 5 minutes and 30 days
  kept; sessions expired a minute and a millisecond ago deleted with their attributes (`ON DELETE
CASCADE`), one alive kept; a second run → `(0, 0)`; no `activity_log` line of its own.
  **Not covered:** one job failing while the other still runs (it needs a broken table or a
  mocked repository; the code path is a plain try/catch).
- **Checked that it catches mistakes:** the constraints test found the V3_1 gap on its own;
  `minusYears(3)` instead of 2 → 1 failure; sessions deleted only an hour after expiry → 1. All
  restored; 174 tests, 0 failures; `lfae_test` empty afterwards (and at version 3.3).

### Step 9, done (2026-12-10)

Isaac asked Claude to write all of it.

- **`.env.example`** (committed; `.gitignore` only ignores `.env`): the five variables, no values,
  one comment each.
- **`README.md`:** run it locally in five steps (`.env`, `docker compose up -d` and creating
  `lfae_test` on an older volume, the API, the client, signing in from `4200`), and the tests.
- **`CLAUDE.md`:** the stack, `.env.example`, the new packages, every error code, a **Security**
  section (rules in `SecurityConfig` and a row in `SecurityRulesTest`, `@AuthenticationPrincipal
LfaeUser`, logging changes, ending sessions through the event, the `Clock`, what never to do),
  a **Tests** section (`lfae_test`, rollback or self-cleaning, `@WithLfaeUser`, `csrf()` and
  `@DirtiesContext`, plain-SQL constraint tests) and the current status.
- **`LFAE.Docs`:** a Tests section and the `CHECK`/`NULL` trap (part 8.5), no more step numbers, and
  the "what exists" note says built, tested, not deployed, not used by the client yet.
- **Found while writing it:** the client has no `ERROR_I18N_KEYS` entry for `BAD_REQUEST` (part
  6.8 said it had; corrected there), and changing a language wrote no `activity_log` line.
- **Decided after the PRs were opened** (Isaac, 2026-12-10): the client's `BAD_REQUEST` waits for
  the client's adaptation, with the other 7 codes (nothing breaks meanwhile: a 400 already shows
  the generic error). The language log is fixed now, in PR #2 (`7121f37`):
  - `LanguageService.update(actorId, code, request)` writes one `update` line (`target_type`
    `language`, `target_id` the code) when something changed; same values or a refused change →
    none. Making a language the default also unsets the old one: still one line, for the language
    edited.
  - `target_name` is the language's name **in the site's default language**, read **before** the
    default may move (making Spanish the default logs "Spanish", named in English). Its code if
    untranslated. New query `LanguageTranslationRepository.findName(code, displayCode)`.
  - The controller passes `@AuthenticationPrincipal LfaeUser`. `ActivityLog.languageUpdated` and a
    `TARGET_LANGUAGE` constant (the old "until step 6 decides" comment on `TARGET_USER` replaced:
    target types stay plain strings, so a new module adds one without a migration).
  - Tests: 4 more in `LanguageServiceTest` (no longer `@InjectMocks`: it builds the service with a
    fixed `Clock`), `findName` in `LanguageTranslationRepositoryTest`, and `LanguageControllerTest`
    (HTTP `PUT` as an owner → the line names him and "French"). Removing the `save` → 3 failures.
    180 tests, 0 failures.
- **PRs (2026-12-10):** [LFAE.Api#2](https://github.com/Teran093/LFAE.Api/pull/2) into
  `dev-api-restructure`. It lists every change, the 8 codes the client must map (`BAD_REQUEST`,
  `ACCESS_DENIED`, `CSRF_TOKEN_INVALID` and the five 409s), the setup (`.env`, `lfae_test`, the
  client's `dev-users`), six manual test steps and what's left out.
  [LFAE.Docs#1](https://github.com/Teran093/LFAE.Docs/pull/1) into its `main`, to merge with or
  after the API's. The client's `dev-users` (only `xfwd`) has no PR yet.
- **Not done:** the link to the "Qué revisar en el código" section of Isaac's Spring report (a
  private Claude doc Claude can't reach from here), and keeping that report in step with steps 7–9.

### Local database

- **If the local database refuses `DB_PASSWORD`:** `POSTGRES_PASSWORD` only applies when the volume
  is first created, so a volume made with an older password keeps it. Set it again from inside the
  container, without losing data:
  `docker exec lfae-db sh -c 'echo "ALTER USER lfae_admin PASSWORD :'\''pw'\'';" | psql -q -U lfae_admin -d lfae -v pw="$POSTGRES_PASSWORD"'`.

How the work is split (2026-12-02): Isaac writes the code, one small step at a time; Claude
explains each step, reviews it, writes the Javadocs and comments, runs `./mvnw test`, updates this
file and commits.

### Part 3.4, done (2026-12-03)

`security/SecurityConfig` (`fa9a0d5`), built in blocks:

| Block | What                                                                                                      |
| ----- | --------------------------------------------------------------------------------------------------------- |
| 1     | Rules: `ERROR` dispatch permitted, `GET /api/languages` public, `PUT /api/languages/*` owners, `denyAll`  |
| 2     | `oauth2Login` under `/api` with `LfaeOidcUserService`; success → `/dashboard`, failure → `?error=…`       |
| 3     | `prompt=select_account` (a `DefaultOAuth2AuthorizationRequestResolver` with a customizer)                 |
| 4.1   | `exceptionHandling` hands rejections to `GlobalExceptionHandler`: `UNAUTHORIZED` 401, `ACCESS_DENIED` 403 |
| 4.2   | `requestCache` off                                                                                        |
| 4.3   | `csrf.spa()`: `XSRF-TOKEN` cookie, `X-XSRF-TOKEN` header (Angular's `HttpClient` default names)           |

- **Brought forward from 3.5:** the `google` registration in `application.properties` (`client-id`
  and `client-secret` from `.env`, `scope=openid,email`, `redirect-uri` under `/api`). Without it
  `oauth2Login` has no `ClientRegistrationRepository` and the app doesn't start. `.env` holds
  placeholders (`pending`) until the dev client exists.
- **Checked by hand with `curl`** (API running, no session): `GET /api/languages` 200 with the
  `XSRF-TOKEN` cookie; unknown path 401 **without** `Set-Cookie: SESSION`; `PUT` without the token
  403 (CSRF), with cookie and header 401; `/api/oauth2/authorization/google` 302 to Google with
  `scope=openid email` and `prompt=select_account`. `./mvnw clean test`: 29 tests, 0 failures.
- **Why the handlers delegate to `HandlerExceptionResolver`:** `@RestControllerAdvice` only sees
  exceptions thrown in controllers; security rejections happen in filters. `@Qualifier
("handlerExceptionResolver")` because Boot's `DefaultErrorAttributes` is a second bean of that type.
- **An anonymous request refused by a role rule gets 401, not 403:** Spring turns the
  `AccessDeniedException` into an `AuthenticationException` for anonymous users.
- **`csrf.spa()` writes the token cookie on the first request**, a public `GET` included (checked
  on 7.1.2): Angular has it before its first write. It's a cookie, not a session: no row in
  `spring_session`.

### Part 3.5, done (2026-12-03)

- **Dev OAuth client** created (see below); its id and secret are in `.env` (checked by key only).
- **The host behind the dev proxy:** `changeOrigin: true` makes the API see `localhost:8080`, so
  `redirect_uri` and the post-login redirects came out on `8080`. Fixed with forwarded headers, the
  same mechanism the Worker will need in front of Cloud Run: `"xfwd": true` in the client's
  `proxy.conf.json` (`4355f73`, client branch `dev-users`, created from `main`) and
  `server.forward-headers-strategy=framework` in the API (`7832537`).
- **Checked by signing in** at `http://localhost:4200/api/oauth2/authorization/google`: with no user,
  `/dashboard/login?error=no_access` on `4200` and a `login_rejected`/`not_registered` row; after an
  `INSERT` of Isaac as owner by hand (until step 5), `/dashboard`, `google_subject` and
  `last_login_at` set, a `login` row, one `spring_session` row. `./mvnw test`: 29 tests, 0 failures.
- **For `dev-deploy`:** `framework` trusts `X-Forwarded-*` from any caller. Cloud Run is reachable
  without the Worker, so decide there whether that matters (the headers only change URLs in the
  caller's own responses, and Google rejects unregistered redirect URIs) or restrict who can call it.

#### The dev OAuth client in Google Cloud (created 2026-12-03)

Created with Isaac's personal account, for local development only. The production one goes in
`dev-deploy`, under a ministry account (see [Before merging](#before-merging)). The console was in
Spanish, so the Spanish labels are in brackets.

1. **Project:** [console.cloud.google.com/projectcreate](https://console.cloud.google.com/projectcreate),
   name `lfae-dev`, no organization (Sin organización). No billing account: OAuth is free.
2. **Consent screen:** APIs & Services → OAuth consent screen (Pantalla de consentimiento de
   OAuth), or Google Auth Platform:
   - App name `LFAE Dev`; support and developer contact emails: Isaac's.
   - Audience (Público): **External** (Externo). Publishing status: **Testing** (Prueba), so only
     the test users can sign in.
   - Test users (Usuarios de prueba): Isaac. João is still to be added (see
     [To tell João](#to-tell-joão)).
   - Scopes: none added. `openid` and `email` are basic and need no review by Google.
3. **Client:** Credentials → Create credentials → OAuth client ID (Credenciales → Crear
   credenciales → ID de cliente de OAuth), or Clients → Create client:
   - Type **Web application** (Aplicación web), name `LFAE API (local)`.
   - Authorized JavaScript origins: empty. The API exchanges the code with Google, not the browser.
   - Authorized redirect URI: `http://localhost:4200/api/login/oauth2/code/google`. Port **4200**,
     because people sign in through Angular and the dev proxy forwards `/api/**`. Google compares it
     character by character with the one the API sends; any difference gives `redirect_uri_mismatch`.
4. **Credentials:** the client id and secret are kept in Isaac's password manager, then copied to
   `.env`. Never in the repository or in a chat.

Isaac's questions about this setup, to go through later:

- TODO: Isaac to add them here.

Decision left for later (raised 2026-12-03): **caching public endpoints.** Spring Security sends
`Cache-Control: no-store` on every response, and `csrf.spa()` adds `Set-Cookie: XSRF-TOKEN` to
public `GET`s; either stops the Worker from caching them. If public lists should be cached (to
avoid waking Neon), both have to go for those endpoints only. Decide with the deployment.

### Part 3.3, done (2026-12-03)

| Step | What                                                                                | State            |
| ---- | ----------------------------------------------------------------------------------- | ---------------- |
| 1    | Enums `ActivityAction`, `LoginRejectionReason` and their converters                 | Done (`5a588ba`) |
| 2    | `ActivityLog` entity (`@Immutable`, static factories) and `ActivityLogRepository`   | Done (`5a588ba`) |
| 3    | `config/ClockConfig`: the `Clock` bean (`Clock.systemUTC()`)                        | Done (`5a588ba`) |
| 4    | `services/LoginResult` (sealed: `Accepted`, `Rejected`) and `services/LoginService` | Done (`5a588ba`) |
| 5    | `security/LfaeOidcUserService`                                                      | Done (`37c0fcb`) |

- `./mvnw clean test` after part 3.3: 29 tests, 0 failures (`contextLoads` wires
  `LfaeOidcUserService`). It isn't called by anything yet: part 3.4 plugs it into `SecurityConfig`
  (`.oauth2Login(o -> o.userInfoEndpoint(u -> u.oidcUserService(...)))`), and its own tests come in
  step 8.
- `LfaeOidcUserService.NO_ACCESS` (`"no_access"`) is what part 3.4's failure handler compares to
  choose between `?error=no_access` and `?error=failed`.

Carried over from part 3.1:

- `User.setEmail` normalizes what is **stored**, not what is **searched**: callers of
  `UserRepository.findByEmail` pass the email already trimmed and lowercased (`Locale.ROOT`), or
  `Isaac@Example.com` finds nothing. Keep it in mind in part 3.3.
- `./mvnw clean test` after part 3.1: 29 tests, 0 failures, on a database recreated from scratch
  (`1, 2, 3.0, 3.1, 3.2`).

Decisions left for later:

- **`ActivityLog.targetType`: `String` or an enum?** (raised 2026-12-03, part 3.3). It's a `String`
  for now: no login line has a target, and the column has no `CHECK`. Decide in step 6, once the
  endpoints show which target types exist (`user`, `language`, later `church`, `event`…). An enum
  with a converter (like `ActivityAction`) would catch typos at compile time; if chosen, also add a
  `CHECK` on `activity_log.target_type`.

Decided in part 3.3 (2026-12-03):

- **Two classes, so a rejection's log line survives:** `LoginService` (`services/`,
  `@Transactional`) applies the rules, writes the user and the `activity_log` line, and **returns** a
  `LoginResult`; `LfaeOidcUserService` (`security/`, no transaction) turns a `Rejected` into the
  `OAuth2AuthenticationException` after the commit. Throwing inside the transaction would roll the
  `login_rejected` line back. Two classes and not two methods: `@Transactional` works through
  Spring's proxy, which a call inside the same class skips.
- **`LoginService` takes three plain values** (`googleSubject`, `email`, `emailVerified`), not
  Spring's `OidcUserRequest`, so it knows nothing of OAuth2 and its tests need no Google objects.
  It returns its own `LoginResult`, not `LfaeUser`, so `services/` doesn't depend on `security/`.
- **The claims are read from the ID token** Spring has already verified, instead of delegating to
  Spring's `OidcUserService`, which would make a second HTTP call to Google's userinfo endpoint for
  a profile we don't use.
- **The rule order** (as coded): by `sub` → deactivated, or accept (following a verified email
  change if no other user has it); else unverified/missing email → `email_unverified`; by email →
  `not_registered`, then `account_mismatch` (already linked to another `sub`), then `deactivated`,
  else link the `sub` and accept. `account_mismatch` is checked before `deactivated` because it's the
  more useful reason for an owner.
- **`LfaeOidcUserService` switches over `LoginResult` with record patterns and no `default`:**
  `LoginResult` is `sealed`, so a third result type would stop the `switch` compiling instead of
  falling into a silent `default`. `email_verified` missing from the token (`null`) counts as
  unverified (`Boolean.TRUE.equals(...)`), never as a `NullPointerException`.
- **The time is taken once per login** (`Instant.now(clock)`), so `last_login_at` and the log line's
  `occurred_at` are the same instant.
- **An email change from Google isn't logged** in `activity_log`: it isn't an edit, the log keeps
  no before/after values, and the `login` line of that moment is already there.
- **`ActivityLog` is `@Immutable` with a private constructor and static factories** (`login`,
  `loginRejected`), so Java can't build a line the table's checks would refuse. More factories come
  with the endpoints. Its id is a `BIGINT` identity (`Long`), never exposed in public URLs.
- **New package `config/`** for application-wide beans (`ClockConfig`). Add it to `CLAUDE.md` in
  step 9.
- **A login never touches `updated_at` / `updated_by`.** Linking the Google account, taking a new
  email from Google and `last_login_at` aren't edits: `updated_*` answers "who last edited this
  user in the dashboard".
- **A new email from Google that another user already has is ignored**: the user keeps the old
  email and signs in. Updating it would break `UNIQUE (email)` and block them over a row they can't
  see; taking it from the other user could merge two people. It's harmless: once linked, a user is
  matched by `google_subject`, and the other row can never link (Google emails are unique, so that
  email always arrives with this user's `sub`). An owner deactivates the leftover row.

Decided in part 3.2 (2026-12-03), `security/LfaeUser`:

- **Our own principal, a `record LfaeUser(UUID id, Role role) implements OidcUser, Serializable`**,
  not Google's `DefaultOidcUser`: the session (serialized into `spring_session`) keeps no personal
  data from Google, and `@WithLfaeUser` needs no fake Google token. A record also skips Java's
  `serialVersionUID` check, so stored sessions survive redeploys that change the class.
- **`getName()` is the user id**: Spring Session writes it to `PRINCIPAL_NAME`, which is how all of
  a user's sessions are found and ended (role change, deactivation, "sign out on every device").
- **`getAuthorities()` is `ROLE_<NAME>`** (`ROLE_OWNER`), for `hasRole("OWNER")` in part 3.4.
- **`getIdToken()` throws** instead of returning `null` (the interface promises non-null). Checked
  in Spring Security 7.1.2: only Google logout (`OidcClientInitiatedLogoutSuccessHandler`), token
  refresh and OIDC back-channel logout read it, and we use none of them. Claims and attributes are
  empty maps; `getUserInfo()` is `null` (allowed).

## Working agreements

- Simple and medium decisions are taken directly and recorded here. Very large changes (data model
  overhauls, stack or architecture changes, undoing João's work) are discussed with João first.
- Code, comments, commits, PRs and this file are in English.

## Why this branch exists

The events feature (public reads, `/api/admin/events`, the `V4` migration) and the countries
endpoint were built very quickly and went straight to `main`, before the design decisions behind
them were taken. This branch takes the API back to a small, clean base so those decisions can be
made first and the features rebuilt on top of them.

Nothing is lost: the removed work is kept in git tags as a reference (see below).

Since there is no real data yet, the Flyway scripts can still be rewritten. Doing it now, before
the first deploy, leaves one clean script per group of tables instead of a chain of fixes.

The branch has no pull request yet on purpose: the restructure is done here first, to judge
whether it's worth merging.

## Changes so far

| Commit    | Change                                                                                                                                                                                                                                           |
| --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `c5d6aa5` | Reverts the event commits (`2c266dd`..`e0ab425`): entities, public and dashboard endpoints, tests, the `V4` migration and the event streams draft. Languages, the country entities, `DisplayLanguageResolver` and the English API messages stay. |
| `3c2aaea` | Folds the `V3` fix into `V2`: `country_translations.language_code` is created as `VARCHAR(2)` with the ISO 639-1 check. `V3` is deleted.                                                                                                         |
| `38934e2` | Tidies `V1` and `V2` with the same tables and data: constraints named after their table, country names can't be blank, one formatting style, schema first and seed data after it.                                                                |
| `d7c0f34` | Seeds only European countries (`US` removed): DE, ES, FR, GB, IT, PT.                                                                                                                                                                            |

The migrations are now:

- `V1__create_languages_table.sql`: `languages` + `language_translations`.
- `V2__create_countries_table.sql`: `countries` + `country_translations`.

`./mvnw clean test`: 29 tests, 0 failures, against a database created from scratch.

## Decisions

### Branches

- **One branch per module** (2026-12-02), created from this one (`dev-users`, then `dev-churches`, then events…), merged back here through a PR into this branch once tested, and a final PR of everything into `main`.
  - Migrations can still be edited until the final PR into `main` (no deploy has data yet): if events need a change in `V4`, `V4` is changed instead of adding a fix script.
  - One migration number per module, in order: `V3` for users, `V4` for churches (with images, meeting types and consents), `V5` for events. Two branches never use the same number.
  - Inside a module, one file per topic with sub-versions (2026-12-02): `V3_0__create_users_table.sql`, `V3_1__create_activity_log_table.sql`, `V3_2__create_spring_session_tables.sql`. Flyway reads `_` as a dot and orders `3.0 < 3.1 < 3.2 < 4`, so a table goes after the ones it references. The first file is `V3_0`, not `V3`, so file explorers list them in the same order (they sort `_` after digits).
  - If `main` gets changes meanwhile (e.g. an urgent fix), they are brought into this branch before the next module's branch is created.
- **Users and deployment are separate branches** (2026-12-02). `dev-users` is built and tested entirely on a local machine; everything needed to run in production goes in `dev-deploy`, created after `dev-users` is merged here and before `dev-churches`, so the riskiest part (the native image with Spring Security) is proven before more modules are built on it. `dev-deploy` adds no migration.
  - **Split in two on 2026-12-14** (see [`dev-deploy` progress](#dev-deploy-progress)): `dev-deploy` (phase A, local: the native image and the production configuration) before `dev-churches`, and `dev-deploy-cloud` (phase B: Actions, Cloud Run, Neon, the Worker) after it, once the accounts exist. The table below still lists the whole deployment's content.

#### What goes in each branch

| `dev-users` (local only)                                                                             | `dev-deploy`                                                                                                                                                   |
| ---------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Spring Security, the OAuth2 client, Spring Session JDBC                                              | GraalVM native image: build it, add the hints it needs, check login and sessions on it                                                                         |
| `V3`: `users`, `activity_log`, Spring Session tables                                                 | Dockerfile and the deploy GitHub Action (tests, native build, smoke check, Artifact Registry keeping 3 images, Cloud Run)                                      |
| Google login, sessions, CSRF, the 30-day limit                                                       | Production configuration: Neon connection, secrets in Cloud Run, forwarded headers so login redirects use the public domain                                    |
| First owner from `LFAE_BOOTSTRAP_OWNER_EMAIL`                                                        | Weekly GitHub Actions: call `/api/internal/housekeeping`, and `pg_dump` into R2                                                                                |
| `/api/me`, `/api/dashboard/users`, `/api/dashboard/activity`, protecting `PUT /api/languages/{code}` | Accounts with the ministry's Google account: Google Cloud project, 1 € budget alert, production OAuth client, Neon (0.25 CU cap), R2 bucket and lifecycle rule |
| `POST /api/internal/housekeeping` and its token                                                      | The "what to do if…" guide                                                                                                                                     |
| Tests with mocked users of each role, no Google                                                      |                                                                                                                                                                |
| Dev OAuth client (Isaac's personal account, `localhost` redirect URIs)                               |                                                                                                                                                                |

- **Client side of the deployment** goes in its own `LFAE.Client` branch, together with `dev-deploy`: the Worker forwarding `/api/**` to Cloud Run, the KV cache and its invalidation, the production `API_BASE_URL`, and checking SSR's CPU time.
- **Not in any branch:** moving Hostinger's DNS and email (see [Deployment](#deployment)). It's done by hand, before cancelling the hosting.

### Users and roles

- **Three fixed roles in code** (cut from five on 2026-12-02 after João's reply), no configurable permission tables:
  - `owner` (Isaac and João): everything, including users, roles, the catalogs (languages, countries, meeting types), the trash and the activity log. Nobody can remove an owner's role or delete their account. Two owners so the dashboard never depends on one person.
  - `editor` (lead volunteers: young adults trusted with more responsibility than the youths): create, edit and delete churches, events and images. No users or catalogs.
  - `contributor` (youths): create and edit events. No deleting. They read churches in the dashboard (to pick an event's church) but can't change them (2026-12-14).
  - Dropped: `admin` (owners do its job) and `church_manager` (João: church leaders won't use the dashboard, and church info is kept up to date by LFA). So no `user_churches` table and no per-church event limit.
  - Each youth gets their own account, not a shared one: it costs the same, the activity log knows who did what, and removing one person doesn't mean changing a shared password.
- **Technical settings get their own permission, not a role** (2026-12-02). If the dashboard ever has complex or risky settings (ones that could break the site), they are gated by a permission given to specific people, independent of the role. At first only Isaac has it, and he decides whether others (João included) can see or change those settings. Not built until such settings exist: then it's a column or a small table, nothing to redo.
- **Sign in with Google** (2026-12-02). Google only proves who the person is; our `users` table decides who can enter and with which role. An owner adds the person's email and role first; a valid Google account that isn't in `users` is rejected. Deactivating a user blocks them at once. People without Gmail can create a Google account with their usual email.
- **Session cookie, not JWT** (2026-12-02): Spring Security's Google login, sessions stored in PostgreSQL (Spring Session JDBC, so restarting the API logs nobody out), an `HttpOnly` cookie and Spring's CSRF protection. Deactivating a user deletes their sessions, so it takes effect at once.
  - A session ends after 8 hours without activity, and after 30 days at most.
  - The website's Worker forwards `/api/**` to the API, so the API is on the same origin as the website: the cookie works with `SameSite=Lax` and there is no CORS (see [Deployment](#deployment)).
  - "Sign out on every device" in each user's profile; owners can end any other user's sessions.
- **`users` table** (2026-12-02): `id` (UUID), `email` (unique; what owners add and what is matched on login), `google_subject` (Google's stable account id, filled on the first login, so a later email change in Google still matches), `display_name` (written by the owner, not taken from Google), `role` (one per user), `active` (deactivate instead of delete, so the activity log keeps who did what), `last_login_at`, `created_at`, `created_by`. No Google photo (a request to Google for nothing) and no preferred language yet (added with the dashboard's i18n).
- **First owner:** on startup, if `users` has no owner, the API creates one from the `LFAE_BOOTSTRAP_OWNER_EMAIL` environment variable. Once an owner exists the variable is ignored. No email is written in the repository.
- **Tests don't use Google:** they mock a user with each role (Spring Security test support).
- **Taken while building `dev-users`** (2026-12-02):
  - **`Role` is a Java enum, not a table.** A role is only useful for the rules written for it in `SecurityConfig`, so a new role always needs code anyway: the list lives next to its rules, and the compiler catches typos. The database keeps the `CHECK` on `users.role`, which protects as much as a foreign key to a `roles` table for three fixed values. A table would only make sense for permissions configurable from the dashboard (rejected) or role names translated in the database (the client translates them).
  - **`RoleConverter` (`@Converter(autoApply = true)`)** maps `OWNER` to `'owner'`: `@Enumerated(EnumType.STRING)` would write `OWNER`, which the `CHECK` rejects.
  - **`Locale.ROOT` in every `toLowerCase`/`toUpperCase`**, so a machine set to Turkish doesn't turn `OWNER` into `owner` with a dotless `ı`.
  - **Dates are `Instant`** (maps to `TIMESTAMPTZ`, stored in UTC), set by the API from the injected `Clock`.
  - **`users.created_by` and `updated_by` are plain `UUID` fields, not `@ManyToOne User`:** the foreign key is in the database, and loading a user doesn't drag in who created them. When the name is needed, it's looked up on purpose.
  - **The entity lowercases the email itself** (`setEmail`), so no service can forget; the `CHECK` is the safety net.
- **Taken while planning `dev-users`** (2026-12-02):
  - **Dashboard endpoints live under `/api/dashboard/**`**, not `/api/admin/**`: the `admin` role no longer exists.
  - **An owner can make someone else an owner, but nobody can remove the owner role.** That's how Isaac makes João an owner from the dashboard (the bootstrap variable only creates the first one).
  - **Changing someone's role ends their sessions**, like deactivating them: the new role applies at once, and the API doesn't have to reload the role on every request. **Changed on 2026-12-05:** the API now reads the role and the active flag on every signed-in request (part 6.0.5), so this is no longer needed to apply the new role.
  - **Periodic jobs are triggered from outside**, not with `@Scheduled`: Cloud Run stops the API when there is no traffic, so a timer inside it wouldn't run. `POST /api/internal/housekeeping` (protected by a secret token) deletes old activity lines and expired sessions, and later the trash and R2's orphan files. A weekly GitHub Action calls it; the workflow comes with the deployment.
  - **Login endpoints under `/api`** (`/api/oauth2/authorization/google`, `/api/login/oauth2/code/google`), so they pass through the Worker in production and through the dev proxy locally.
  - **How a Google login is matched** (reviewed 2026-12-02): first by `google_subject`; if the email Google sends changed, `users.email` is updated. Otherwise by email (lowercase, only when Google says `email_verified`), and only if that user has no `google_subject` yet; then it's saved. An email already linked to another `google_subject` is rejected.
  - **Google shows the account chooser every time** (`prompt=select_account`), so someone signed in to several Google accounts picks the right one instead of being rejected silently.
  - **Rejected logins say only "no access"**: the client gets `/dashboard/login?error=no_access` (not registered, deactivated, unverified email or linked to another account) or `?error=failed` (cancelled at Google, or a technical error). It doesn't tell a stranger which emails exist. The exact reason goes in `activity_log.reason` (`not_registered`, `deactivated`, `email_unverified`, `account_mismatch`), only on `login_rejected` lines, so an owner can see why someone can't get in.
  - **After signing in, always `/dashboard`.** The API takes no "return to" address (it would be an open redirect). If the client wants to send the person back to the page they asked for, it keeps that path itself (`sessionStorage`) and only accepts paths under `/dashboard`.
  - **Redirects are relative** (`/dashboard`), so they work behind the Worker and the dev proxy alike. Locally, sign in from `localhost:4200`.
  - **Owners can unlink a user's Google account** (`POST /api/dashboard/users/{id}/google/unlink`): empties `google_subject`, ends that user's sessions and logs `google_unlink`. For the `account_mismatch` case (the person deleted their Google account and made a new one with the same email): the next login links the new account. Its own endpoint rather than a `PATCH` field, because it's an action with side effects.
  - **Sessions only for signed-in users** (reviewed 2026-12-02): public endpoints never create one, and Spring's "saved request" is turned off (the API answers 401, it doesn't redirect), so visitors never write a row to `spring_session` or wake the database. The only session before signing in is the short one that holds Google's `state` during the login, and it's replaced on success.
  - **Spring Session's own cleanup timer is turned off** (`cleanup-cron` = `-`): it queries the database every minute while the API is running, which would keep Neon awake. Expired sessions are already refused when read; the weekly housekeeping deletes their rows.
  - **The session cookie has no `Domain`** (host-only, `Path=/`), so it isn't sent to `images.lifeforall-europe.org` or any other subdomain.
  - **Several devices at once, no limit**: each device has its own session; "Sign out on every device" ends them all.
  - **CSRF applies to every `POST`, `PUT`, `PATCH` and `DELETE`** except `POST /api/internal/housekeeping`, which uses no cookie (it's called by a GitHub Action with its own token).
  - **First owner, in detail** (reviewed 2026-12-02). On every startup, in one transaction:
    - An owner already exists → the variable is ignored.
    - No owner and the variable is empty → the API starts and logs a warning (nobody can sign in yet). The first-deploy checks catch it.
    - No owner and the variable is set → it creates the user: email in lowercase, role `owner`, active, `created_by` empty, `display_name` from the part before the `@` (renamed later from the dashboard). Logs `create` in `activity_log` with no `user_id` (the system did it).
    - The email already belongs to a user (e.g. after restoring a backup with no owner) → that user becomes an active owner instead of creating a second one, and `role_change` is logged.
    - Not a valid email → the API doesn't start: it's a configuration mistake.
    - Two instances starting at once: the unique email stops the second one, which ignores the error.
    - The email isn't written to the logs, only the new user's id.
  - **An owner can deactivate another owner, as long as at least one active owner is left** (Isaac, 2026-12-02). Nobody can deactivate themselves, so a slip can't lock the last one out. Their role stays `owner` (it still can't be removed), and an owner can reactivate them. Both owners deactivating each other at the same moment can't leave zero: the check locks the owner rows (`SELECT … FOR UPDATE`) before counting.
  - **`dev-users` endpoints** (reviewed 2026-12-02). Every change is logged in `activity_log`; deactivating a user also ends their sessions (a role change doesn't since 6.5).

    | Endpoint                                         | Who                             | Notes                                                                                                                                                                                                                                                                                          |
    | ------------------------------------------------ | ------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
    | `GET /api/me`                                    | Signed in                       | `id`, `email`, `displayName`, `role`. The client's way to know who is signed in (the session cookie can't be read by JavaScript).                                                                                                                                                              |
    | `POST /api/logout`                               | Anyone                          | 204.                                                                                                                                                                                                                                                                                           |
    | `POST /api/me/sessions/revoke`                   | Signed in                       | Ends **all** their sessions, this one included. 204.                                                                                                                                                                                                                                           |
    | `GET /api/dashboard/users`                       | Owners                          | All users, no paging (a small team): active first, then by name. Shows `linkedToGoogle` (yes/no), never `google_subject`.                                                                                                                                                                      |
    | `GET /api/dashboard/users/{id}`                  | Owners                          | One user, for the edit page.                                                                                                                                                                                                                                                                   |
    | `POST /api/dashboard/users`                      | Owners                          | `email`, `displayName`, `role` (`owner` allowed). 201 with `Location`.                                                                                                                                                                                                                         |
    | `PATCH /api/dashboard/users/{id}`                | Owners                          | Any of `displayName`, `email`, `role`, `active`.                                                                                                                                                                                                                                               |
    | `POST /api/dashboard/users/{id}/sessions/revoke` | Owners                          | 204.                                                                                                                                                                                                                                                                                           |
    | `POST /api/dashboard/users/{id}/google/unlink`   | Owners                          | 204, also if it wasn't linked.                                                                                                                                                                                                                                                                 |
    | `GET /api/dashboard/activity`                    | Owners                          | Filters `userId`, `targetType`, `action`, `from`, `to`; newest first; `page` and `size` (50 by default, 100 at most). Each line carries the user's current `displayName`. Our own page shape (`content`, `page`, `size`, `totalElements`, `totalPages`), not Spring's `Page` serialized as is. |
    | `PUT /api/languages/{code}`                      | Owners                          | Open today.                                                                                                                                                                                                                                                                                    |
    | `POST /api/internal/housekeeping`                | `Authorization: Bearer <token>` | Answers how many rows it deleted. The token is compared in constant time; with no token configured the endpoint answers 404.                                                                                                                                                                   |

  - **The email can be fixed only until the first login** (typo when adding someone). Once linked to Google, it's kept up to date from Google, and the API rejects editing it (`EMAIL_MANAGED_BY_GOOGLE`).
  - **New error codes:** `UNAUTHORIZED` (401), `ACCESS_DENIED` and `CSRF_TOKEN_INVALID` (403; the second added in part 6.8), `RESOURCE_NOT_FOUND` (404; `USER_NOT_FOUND` dropped in part 6.8), `USER_EMAIL_TAKEN`, `OWNER_ROLE_IS_PERMANENT`, `LAST_ACTIVE_OWNER`, `CANNOT_DEACTIVATE_SELF`, `EMAIL_MANAGED_BY_GOOGLE` (409), and the existing `VALIDATION_ERROR` (400). The client maps them in `ERROR_I18N_KEYS`.
  - **Housekeeping, in detail** (reviewed 2026-12-02):
    - Deletes `activity_log` lines older than 2 years and `spring_session` rows already expired. Later modules add their own jobs (the 90-day trash, R2's orphan files) to the same endpoint.
    - Each job runs in its own transaction, so one failing doesn't undo the others; the answer lists what each one deleted (`{"activityLinesDeleted": 12, "sessionsDeleted": 40}`).
    - Safe to call twice: a second call just deletes nothing.
    - It doesn't log itself in `activity_log` (it would add a line every week for nothing). Trash purges will log one `purge` line per record, with no `user_id`.
    - Token in `LFAE_HOUSEKEEPING_TOKEN`, at least 32 random characters. A missing or wrong token answers 401; no token configured answers 404. It never creates a session.
    - Locally it's called by hand (`curl` with the token from `.env`).
    - **How it was built** (proposed by Claude and built on 2026-12-10; see "Step 7, done"):
      - `lfae.housekeeping-token=${LFAE_HOUSEKEEPING_TOKEN:}`. Set but shorter than 32 characters →
        the API refuses to start, so a weak token is never used.
      - `InternalController` checks the token itself, in constant time (`MessageDigest.isEqual`):
        no token configured → 404; missing or wrong → 401 through the existing 401 handler. In
        `SecurityConfig` the path is `permitAll()` and the **only** one ignored by CSRF (no cookie,
        nothing to forge).
      - `HousekeepingService.run()` runs each job in its own `TransactionTemplate` (like
        `BootstrapOwner`): `ActivityLogRepository.deleteOlderThan(cutoff)` (`@Modifying @Query`;
        2 years back from the `Clock`, in UTC calendar years) and a `JdbcClient` `DELETE` on
        `spring_session` where `expiry_time` (milliseconds) is past; the attributes go with
        `ON DELETE CASCADE`. Answers a `HousekeepingResult` record.
      - If a job fails, the other still runs, then the endpoint answers 500, so the weekly GitHub
        Action shows as failed.
  - **Tests for `dev-users`** (reviewed 2026-12-02):
    - **One table-driven security test** lists every endpoint with the status expected for each case (no session, `contributor`, `editor`, `owner`), so a route without a rule, or with the wrong one, fails. It also checks that an unknown `/api/dashboard/**` path is refused (the default is `denyAll`) and that a write without the CSRF token gets 403.
    - **A test annotation of our own** (`@WithLfaeUser(role = …)`) puts our real principal (the user id and role) in the security context. Spring's `@WithMockUser` builds a different object, so the code that reads the user would fail.
    - **Login rules:** unit tests of `LfaeOidcUserService` with made-up Google claims, one per case (matched by `sub`, linked by email, uppercase email, unverified, not registered, deactivated, linked to another account, email changed at Google). No call to Google.
    - **Time comes from an injected `Clock`** (30-day limit, first owner), so tests set the date instead of waiting.
    - **Repository tests** against the local PostgreSQL, like `LanguageTranslationRepositoryTest`: the `V3` constraints (role, lowercase and unique email, unique `google_subject`, `reason` only on `login_rejected`) and the housekeeping deletes.
    - **A few integration tests** (`@SpringBootTest` with the local database) for what crosses Spring Session: ending all of a user's sessions deletes their rows, and a public request creates none.
    - **No Testcontainers:** tests keep using the Docker database. Since part 8.1, its `lfae_test` database, never `lfae`. The deploy pipeline (`dev-deploy`) gives the tests a PostgreSQL service container of the same version.
    - Test data uses `example.com` emails only.
    - **Not automated:** the real round trip to Google. The PR lists the manual steps (sign in, `/api/me`, a rejected account, checking the rows in DBeaver).
  - **Documentation in `dev-users`** (reviewed 2026-12-02):
    - **`CLAUDE.md`:** a new "Security" section (where the rules live; every new endpoint gets its rule **and** a row in the security test table; how a controller reads the signed-in user; logging changes in `activity_log`; never `csrf.disable()`, never a `GET` that changes data, never log emails or tokens), the new error codes, the new packages, and "Current status" no longer says there is no authentication.
    - **`.env.example`** (new, committed): every variable the API reads, with a one-line comment and **no values** (`DB_PASSWORD`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `LFAE_BOOTSTRAP_OWNER_EMAIL`, `LFAE_HOUSEKEEPING_TOKEN`), so João knows what to fill in.
    - **`README.md`:** short "run it locally" steps, including signing in from `localhost:4200`, and creating `lfae_test` once on an older Docker volume (the `CREATE DATABASE` command under "To resume on another machine").
    - **One development OAuth client for both developers**: Isaac shares its id and secret with João through the password manager, instead of each creating one. Both use the same `localhost` redirect URIs.
    - **The PR** lists the manual test steps, the new error codes the client must map in `ERROR_I18N_KEYS`, and links the "Qué revisar en el código" section of Isaac's Spring report.
    - **Isaac's Spring report** (a private Claude doc) is kept in step with the code: it already explains `@WithLfaeUser` and the security test table.
    - **Two sections so Isaac understands the branch** (asked by Isaac, 2026-12-05: Claude wrote most of steps 4–6.0, and he wants to know how it all works):
      - **How it works** (no code), case by case, with what happens between browser, Worker, API, Google and database: a visitor; signing in (accepted, rejected, technical failure); 8 hours idle and the 30-day limit; deactivating someone or changing their role while signed in; signing out and "sign out on every device"; the first owner, and two instances starting at once.
      - **Technical, for Isaac:** a request's path through the filters, in order; where each rule lives (class and method); the transactions and why each one is where it is; how Spring Session stores sessions; the traps found (`REQUIRES_NEW` in Spring Session, `isNew()`, only `AuthenticationException`s reach the failure handler, PostgreSQL's error detail); how to debug (queries on `spring_session` and `activity_log`) and test locally.
      - **Written early, on 2026-12-05** (before 6.0.5, so Isaac can study steps 1–6.0 first), in `LFAE.Docs`' own `dev-users` branch (`0f5c8ee`): `developers/how-sign-in-works.md` and `developers/sign-in-internals.md`. Step 9 completes them with the endpoints and the clean-up; each part that changes what they describe updates them.
      - Also proposed to Isaac: he writes the simpler parts left (6.1 `GET /api/me`, 6.3 reading users) and tests in step 8, to get hands-on again.
    - **The client is barely touched** in `dev-users`: its own `dev-users` branch (from `main`) only adds `xfwd` to the dev proxy (part 3.5). The login page, `authGuard` and the error mappings come when the client is adapted.
  - **Signing in rotates the session id** (Spring's default, against session fixation). Signing out (`POST /api/logout`, with the CSRF token) deletes the session in the database and logs `logout`; it doesn't sign the person out of Google.
- **Google OAuth client:** Isaac's personal Google account for development (in `dev-users`). The production client is created in `dev-deploy`, in the Google Cloud project owned by the ministry's account (see [Before merging](#before-merging)).
- **The ministry's account owns the services; people sign in with their own accounts** (2026-12-02). The first owner (`LFAE_BOOTSTRAP_OWNER_EMAIL`) is Isaac's personal Google account, in development and in production; Isaac then makes João an owner. Never the shared `staff@` mailbox: the activity log must know who did what.
- **Safety net instead of fewer permissions:** a trash and an activity log (2026-12-02).
- **Trash:** churches and events have `deleted_at` and `deleted_by`; deleted records leave the public site and the dashboard's normal lists.
  - Owners see the trash, where they restore records or delete them for good.
  - Anything in the trash for more than 90 days is deleted for good automatically, so unused personal data (church contacts) doesn't pile up. This applies only to deleted records: past events are never deleted, only hidden from the public site.
  - A deleted church's images stay while it's in the trash and go when it's deleted for good.
- **Activity log** (`activity_log`), written by the API itself: when, who (`user_id`), the action (`create`, `update`, `delete`, `restore`, `purge`, plus login and user actions), the target (type, id and its name at that moment, so the line still makes sense after a purge).
  - Logged: content changes (churches, events, images, meeting types); user changes (adding, deactivating, role changes, ending someone's sessions); logins, including rejected ones.
  - No before/after values, so no copies of personal data end up there. Can be added if ever needed.
  - `target_id` is text (`VARCHAR(36)`), not `UUID` (2026-12-02): languages are logged too, and their id is their code (`es`). A UUID fits exactly in 36 characters.
  - Owners see an "Activity" page (filter by user, record type or dates) and a "History" tab on each church and event.
  - Nobody can edit or delete it from the dashboard, not even owners. Lines older than 2 years are deleted automatically.
  - Deactivated users' lines stay, which is why users are deactivated, not deleted.
- **Invitation letters** are managed by the event's church (church events) or by the conference's coordination team. They hold the names of the church leader or the coordinator, who always give consent.
- **Dropped: per-event assignments** (`event_managers`). João (2026-12-02): the conference team doesn't need its own access. Conference letters are managed by editors and owners.

### Order and scope

- **Users first, then churches, then events** (users moved first on 2026-12-02). With users first, `recorded_by`, `created_by` and `updated_by` can be required from day one, and the dashboard endpoints and their tests are protected from the start. Events depend on churches (an event can take place at one), not the other way round.
- **API only for now.** The client is adapted once the API is reviewed and approved.
- **Churches are entered by hand** from the dashboard. Migrations don't seed church data.

### Churches

- **Work and mission centres are churches**, told apart by a `type` column (`church` / `mission_center`).
- **Location:** city and country are required. Address and map position are optional: some churches meet in homes. A church without a map position shows up in lists and in the country filter, but has no marker on the map.
- **Contact:** optional (contact name, email, phone). If a church has its own contact, it comes first. If it doesn't, the API returns `null` and the client shows the ministry's contact (staff@lifeforall-europe.org).
- **The city is stored in its local name** ("Lisboa", required) and translated in `church_translations` ("Lisbon") only where it changes (2026-12-14).
- **Names live in `church_translations`** (2026-12-02), like languages and countries, written by owners and editors per language. The English
  name (the API's default language) is required, with the usual fallback to it. A name that is the
  same everywhere ("CODE – Torres Vedras") is entered once; a descriptive one ("Church in Gijón")
  can be translated.
- **Coordinates as two columns** (2026-12-02): `latitude NUMERIC(8,6)` and `longitude NUMERIC(9,6)`.
  - Exact decimals (what was typed, no float rounding), about 11 cm of precision. They come out as JSON numbers, which Leaflet takes directly (`L.marker([lat, lng])`).
  - Range checks (-90..90, -180..180), and both set or both empty.
  - PostGIS only if "churches near me" searches are ever needed; it can be added from these columns.
  - The dashboard accepts coordinates pasted from Google Maps ("39.091234, -9.258765") and splits them into the two fields.
- **Readable URLs** (2026-12-02): a UUID as the internal id plus a unique `slug` for the URL (`/churches/torres-vedras` instead of `/churches/3f2a9c1e-…`).
  - One slug for every language: the URL never changes with the language.
  - Generated from the city (or the name), editable by owners and editors; the dashboard warns that old links stop working.
  - Format checked in the database: `^[a-z0-9]+(-[a-z0-9]+)*$`. Accents are removed when generating it ("Gijón" → `gijon`).
  - Two churches in the same city: the dashboard suggests one from the name (`madrid-centro`); the API rejects duplicates with a clear error.
  - The public endpoint looks churches up by slug (`GET /api/churches/{slug}`); dashboard endpoints use the UUID, so editing a slug breaks nothing there.
  - No redirects from old slugs for now (it would need a history table); added only if it's ever needed.
  - Events get slugs too, from the title (2026-12-28).
- **Image files in Cloudflare R2, their data in PostgreSQL** (2026-12-02; first decided as bytes in PostgreSQL, changed with the deployment):
  - Why not PostgreSQL any more: every photo served would wake the API and the database and use Neon's monthly transfer. Served from R2, visits never touch the API.
  - Upload: dashboard → API (checks it, see below) → R2 through its S3-compatible API, under a unique key (`churches/<uuid>.webp`). Then the row in `images` stores that key.
  - Served from a public R2 bucket on its own subdomain (`images.lifeforall-europe.org`), cached by Cloudflare. Not through the Worker: each image would count against its daily request limit.
  - Behind a storage interface in the API, so another S3-compatible storage only swaps that implementation.
  - No leftover files: when a church is deleted for good (from the trash, by hand or after 90 days), its rows are deleted first and its files right after the commit. If deleting a file fails, a weekly job deletes the files in R2 that no row in `images` points to.
  - Size is fine (estimated 2026-12-02): R2 holds about 0.85 GB the first year (church and event photos, invitation letters as PDF, database copies) and grows about 0.45 GB a year, against the free 10 GB. The database holds only text: about 50–60 MB after several years, against the free 1 GB. The large conference albums stay in Google Drive (`/photo-gallery`). Invitation letters, if stored as files, go to R2, never to the database.
  - Generic tables that events can reuse: `images` (R2 key, type, width, height, size), `image_translations` (alt text and caption per language) and `church_images` (`church_id`, `image_id`, `kind` = `cover` / `gallery`, `position` for the gallery order). Events add their own `event_images` later.
  - One optional cover image (without one, the client shows a generic ministry photo) plus one gallery that mixes photos of the church and of its meetings.
  - Alt text is required in English and describes the scene, never naming people; the caption ("Youth meeting") is optional. Both are translatable.
  - The dashboard converts uploads to WebP and strips their metadata (GPS included) in the browser. The API accepts WebP only, checking the file's first bytes, not just the declared `Content-Type`.
  - Limits: 2 MB per image; at most 1920px wide for the cover and 1200px for the gallery; about 20 photos per gallery.
  - An image never changes: replacing one creates a new id. So it's served with `Cache-Control: public, max-age=31536000, immutable`.
  - Width and height are stored, because the client needs them for `NgOptimizedImage` and to avoid layout shifts.
  - Church images are not stored in the client.
- **Meetings:** weekday and time. A church can have several, including weekly meetings of its own (not only the main service).
- **Meeting types are a catalog** (`meeting_types` + `meeting_type_translations`). Each meeting (`church_meetings`) belongs to one church and has a type, a weekday and a time, so "Youth meeting" is written and translated once for every church.
  - Meetings are managed inside each church in the dashboard. The type is picked from a dropdown that can also create a new type on the spot.
  - A small catalog page (like the languages one) translates and renames types. A type used by any church can't be deleted.

### Events

- **An event takes place at a church (`church_id`) or at its own place** (e.g. a rented venue), never both. A database check enforces it.
- **One location per event.** An event held in several places is entered as one event per place. Grouping them (an `event_series` table) is added only if it's ever needed.
- **The location shape is designed once**, in churches, and events reuse it.
- **"Duplicate" button** in the dashboard: copies an event (place, description, images) so only the dates change, e.g. next year's conference from this year's.
- **No `venues` table** (2026-12-02): rented venues rarely repeat. An event's own place lives in its
  own columns. If a place starts repeating, the dashboard can first offer to copy the location of a
  previous event (no new table). A `venues` table is added only if that falls short; since events
  and churches share the location shape, moving the columns to it is a simple migration.
- **Agreed before building them** (Isaac, 2026-12-28), in the branch `dev-events`:
  - **Dates:** a first day, and optionally a last day and times, all local to the place, with no time
    zone. An event leaves the website after its last day and stays in the dashboard.
  - **Texts per language:** title (required in English), summary and description; the city too, for a
    place of its own.
  - **Registration:** `not_needed`, `coming_soon`, `open` (its `https` form is required) or `closed`.
  - **A slug, as in churches** (`/events/spanish-conference-2027`): from the title, editable, one for
    every language, and kept while the event is in the trash.
  - **Drafts:** a new event is not on the website until it's published. **Contributors can publish**:
    events are their job, and the activity log keeps who did it. Moving to the trash is for editors and
    owners; restoring and deleting for good, for owners.
  - **One optional cover**, framed like the churches'. No gallery: the website doesn't show one.
  - **Duplicating** asks for the new dates and makes a draft with the texts, the place and a copy of
    the photo (an image belongs to one event only).
  - **Churches:** one with upcoming events can't go to the trash, and the dashboard lists them. Before
    a church is deleted for good, its place is copied to its past events.
  - Invitation letters come later.
- **Pieces:** 1. tables (`V5_0`) and entities; 2. public reads; 3. dashboard: list, create, edit and
  publish; 4. cover and duplicate; 5. trash and the rules with churches. All done.
- **Taken while writing the public reads (piece 2):**
  - A day ends when it does in Portugal (`Europe/Lisbon`), the last of the ministry's countries: in
    Spain or Germany an event may stay an hour or two longer, but none disappears before it's over.
  - The place has one shape: a church's place and a rented one are sent with the same fields.
  - The form's address is only sent while registration is open.
  - No filter by church: the website reads the whole list, which the Worker keeps, and filters it.
  - **For the client:** the Worker keeps an answer for up to a day, so the page must also hide an event
    that ended meanwhile (`EventService` already compares dates). Add `/api/events` to the Worker's
    `CACHEABLE` and to the transfer cache's `filter`.
- **Taken while writing the dashboard's endpoints (piece 3):**
  - Publishing is its own endpoint (`PUT /{id}/published`), not a field of the form: it has its own
    lines in the activity log (`publish`, `unpublish`), and a form open meanwhile can still be saved.
  - The list has the events to come first, the soonest first, and then the past ones, the latest first.
  - The suggested slug adds the year only when last year's event already has the plain one.
  - An event can't move to a church in the trash, but a past one keeps the church it had.
  - An event with a place of its own keeps its country from being deleted.
  - **For the client:** `event` as a target type, the actions `publish` and `unpublish`, and the new
    error codes (`EVENT_TITLE_REQUIRED`, `UNKNOWN_CHURCH`, `EVENT_CHANGED`, `EVENT_SLUG_TAKEN`,
    `EVENT_SLUG_IN_TRASH`). `COUNTRY_IN_USE` may now be because of events, which the country's page
    doesn't count or list yet.
- **Taken while writing the cover and duplicating (piece 4):**
  - The checks, texts, framing and files of a photo moved from `ChurchImageService` to `ImageService`,
    which both owners use. A change of the cover is one "edited the event" line and doesn't outdate an
    open form.
  - The cover is edited and deleted by its photo's id, so texts typed for a photo that someone else has
    just replaced are refused (`404`) instead of landing on the new one.
  - A duplicate keeps the times, but not an end time that no longer fits in one day. Its registration
    starts as `coming_soon` without the old form, unless none was needed. Its slug is suggested as for a
    new event.
  - An event whose church is in the trash can't be duplicated (`409 EVENT_CHURCH_IN_TRASH`). A cover whose
    file is missing is left out of the duplicate.
  - **For the client:** the code `EVENT_CHURCH_IN_TRASH`, and the photo codes it already knows.
- **Taken while writing the trash (piece 5):**
  - An event not over yet, a draft too, keeps its church out of the trash (`409 CHURCH_HAS_EVENTS`). The
    dashboard lists them from `/api/dashboard/events`, whose events now carry `churchId`.
  - Both sides lock the church's row, so an event added at the very moment its church is trashed is
    refused, or the other way round (`EventChurchLockTest`).
  - A past event keeps a church in the trash, but can't get new dates there, and one still to come isn't
    restored before its church (`409 EVENT_CHURCH_IN_TRASH`).
  - Before a church is deleted for good, all its events (those in the trash too) take its place: its name
    as the venue, its address, position, and the city in each language. Their version goes up, since a form
    open meanwhile still points to the church.
  - The housekeeping purges the events before the churches, and answers with `eventsPurged`.
  - **For the client:** the code `CHURCH_HAS_EVENTS`; `event` lines may also be `delete`, `restore` and
    `purge`. **For LFAE.Docs:** the pages about churches and roles, once the events have their screens.

### Maps

- **Open: whether to use Leaflet at all, and which map provider** (Isaac, 2026-12-26). To be thought
  through on its own, in its own branch, after the churches. Until then the client's `CLAUDE.md` rule
  stays: no Leaflet and no map requests to third parties.
- João agreed to Leaflet on 2026-12-02. If it is chosen:
  - Update that rule in the client's `CLAUDE.md`.
  - The tile server receives the visitor's IP: name it in the privacy policy, or load the map only
    after the visitor asks for it (like Turnstile on the contact form).
  - Check the tile provider's usage policy (OpenStreetMap's public tiles don't allow heavy use).

### Deployment

Decided and approved 2026-12-02. João's limits: **no budget, and nobody has time to
maintain a server**. Isaac covers up to 10 €/month himself if something has to be paid. Leaving the
API and PostgreSQL for a Cloudflare-only setup (D1, Cloudflare Access) was considered and rejected:
it would limit the product too much.

Everything runs on managed free plans, so there is no server to update, patch or back up by hand.
This replaces the VPS recommendation in [docs/deployment-options.md](docs/deployment-options.md).

**Provisional by design (Isaac, 2026-12-14):** these choices fit today's traffic and budget, not
forever. If LFAE grows, a free plan changes or a provider stops fitting, any part can move to a paid
plan or to another platform, and part of what is built for this deployment (the native image, the
Worker's proxy and cache, the GitHub Actions, the Neon settings) would then change or be removed.
Keep saying so wherever the deployment is documented.

| Part               | Where                                                          | Free plan                                      |
| ------------------ | -------------------------------------------------------------- | ---------------------------------------------- |
| Website (SSR)      | Cloudflare Workers, as now                                     | 100,000 requests/day, 10 ms of CPU per request |
| API (Spring Boot)  | Google Cloud Run (`europe-west1`), scales to zero when unused  | 2 M requests, 180,000 vCPU-seconds per month   |
| PostgreSQL         | Neon (Frankfurt), suspends after 5 minutes without queries     | 1 GB, 100 CU-hours and 5 GB transfer per month |
| Image files        | Cloudflare R2, public bucket on `images.lifeforall-europe.org` | 10 GB, 1 M writes and 10 M reads per month     |
| Cached API answers | Workers KV                                                     | 100,000 reads and 1,000 writes per day         |

- **The Worker forwards `/api/**` to Cloud Run** (same origin: no CORS, the session cookie just
  works). It keeps the public answers (events, churches) in KV and deletes them when a write passes
  through it, so visitors almost never wake the API or the database. Cloud Run and Neon usage
  depends on how much the dashboard is used, not on the number of visitors.
- **Cold starts:** the API is built as a **GraalVM native image** (Spring Boot AOT), which starts in
  well under a second. Development stays on the normal JVM; only the deploy builds the native image.
  Fallback if native gives trouble: the JVM with Cloud Run's startup CPU boost (a few seconds on the
  first request after a pause, only felt in the dashboard).
- **Deploy pipeline:** a GitHub Action runs the tests, builds the native image, starts it and checks
  it, pushes it to Artifact Registry (keep only the last 3 images, to stay in the free 0.5 GB) and
  deploys it to Cloud Run. Flyway applies the migrations on startup.
- **Backups:** Neon's own restore history, plus a weekly GitHub Action that runs `pg_dump` into R2. An R2 lifecycle rule keeps the last 12 weeks.
- **Safety limits:** Neon's compute capped at 0.25 CU (autoscaling up to 2 CU would use the 100
  hours 8 times faster); a Google Cloud budget alert at 1 € (Google has no hard spending cap). When
  Workers or Neon run out of their free plan they stop instead of charging; Cloud Run and R2 charge
  (cents) beyond it.
- **Accounts** (Google Cloud, Neon, Cloudflare) are created with the ministry's Google account (see
  [docs/google-account.md](docs/google-account.md)), with Isaac and João as members, so they don't
  depend on one person.
- **Repositories stay on Isaac's GitHub account** (Isaac, 2026-12-14): João is a collaborator. The
  deploy Action trusts them by owner and name, so if they ever move (e.g. to a ministry
  organization), redo the Workload Identity Federation link and the Workers Builds connection.
- **Database access:** Neon gives a normal PostgreSQL connection string (`sslmode=require`), so
  DBeaver works. An open connection keeps the database awake and uses compute hours: disconnect when
  done. Local development keeps the Docker database.
- **Workers' CPU limit:** if Angular SSR needs more than the free 10 ms per request, move to Workers
  Paid ($5/month, paid by Isaac). Check the CPU time in the Cloudflare dashboard when the proxy is
  built.
- **To write when deploying:** a short "what to do if…" guide (where to look when something breaks,
  in which of the three providers).

**Estimated cost per month** (assumptions: 3 pages per visitor, half of them rendered on request,
bots doubling the traffic, 10 dashboard users):

| Visitors per day | If SSR fits in the free CPU limit | If it doesn't |
| ---------------- | --------------------------------- | ------------- |
| 50 to 5,000      | ~1.42 € (the domain only)         | ~6 €          |
| 30,000           | ~1.42 €, at the free limit        | ~6 €          |
| 50,000           | ~6 €                              | ~6 €          |
| 500,000          | ~8–10 €                           | ~8–10 €       |

Real traffic (Hostinger's panel, last 24 hours on 2026-12-02): 558 visitors, 1.4k requests, 86 MB,
bots and crawlers included (47% of requests from the US, 11% Brunei, 9% China, 6% Portugal). That
is the 50–5,000 row: about 1% of Workers' free daily requests.

Today Hostinger costs ~8.40 €/month (Single Web Hosting 83.88 €/year, renews 2027-04-04; `.org`
domain 16.99 €/year, renews 2027-04-10).

**Hostinger:** keep the domain; cancel the hosting once the new site is live.

- The hosting also serves the old site, the DNS (`dns-parking.com`) and the `staff@` mailbox (MX at
  `mx1/mx2.hostinger.com`). Before cancelling:
  - move the DNS to Cloudflare (only the nameservers change), copying every record;
  - move the email to a free service (Cloudflare Email Routing to receive, sending as `staff@`
    through Resend's SMTP, or Zoho Mail's free plan if still offered in Europe);
  - export the mail stored at Hostinger.
- **Turn off the hosting's automatic renewal before 2027-04-04**, or it charges 83.88 € again.

#### Deployment steps

Every step, manual ones included, in order. **(manual)** = done by hand in a provider's panel;
**(code)** = a commit. Items marked _decide_ are medium decisions taken during `dev-deploy`.
Keep the password, recovery codes and tokens of every account in a shared password manager
(Bitwarden, free for two people), never in WhatsApp or in the repository.

**1. Accounts (manual, before or during `dev-deploy`)**

- [ ] Ministry Google account: the existing Gmail `conferenciaseuropeias@gmail.com` (João,
      2026-12-15, instead of a Google account on `staff@`, whose mailbox ends with Hostinger), as in
      [docs/google-account.md](docs/google-account.md). Turn on 2-step verification; its recovery
      phone and email belong to the ministry or to someone who stays with it.
- [ ] Google Cloud project, created with that account. Add Isaac's and João's personal accounts as
      owners.
- [ ] Google Cloud billing account. **Cloud Run and Artifact Registry need a card on file even
      inside the free plan**: Isaac's card (the 10 €/month he covers). Budget alert at 1 €, sent to
      Isaac and João.
- [ ] Turn on the Cloud Run and Artifact Registry APIs (plus Secret Manager if used, see step 4).
- [ ] Neon account with the ministry account; invite Isaac and João. Project in Frankfurt, same
      PostgreSQL major version as `docker-compose.yml` if Neon offers it. Compute capped at 0.25 CU,
      suspend after 5 minutes. Create the database and the API's role.
- [ ] Cloudflare: check which account owns the current Worker. Add the ministry account as a
      member, or move the Worker to it. **R2 also asks for a card on file** even inside the free
      plan (Isaac's).

**2. Google sign-in for production (manual)**

- [ ] OAuth consent screen: external, app name "Life For All Europe", support email `conferenciaseuropeias@gmail.com`,
      scopes `openid`, `email`, `profile` only (these don't need Google's review). **Publish it "In
      production"**: in "Testing" only listed test users can sign in.
- [ ] Authorized domain `lifeforall-europe.org`; Google may ask to verify it in Search Console
      (a DNS TXT record, easier once the DNS is on Cloudflare).
- [ ] Production OAuth client (web application), redirect URI
      `https://lifeforall-europe.org/api/login/oauth2/code/google`. While testing on Cloud Run's own
      address (step 5), its `…run.app` redirect URI too; remove it before going live.

**3. Cloudflare (manual)**

- [ ] Add the zone `lifeforall-europe.org` (free plan) and copy **every** DNS record from Hostinger,
      MX, SPF, DKIM and DMARC included, so mail keeps working.
- [ ] Change the nameservers at Hostinger to Cloudflare's. Check the old site and `staff@` mail
      still work after the change.
- [ ] R2 bucket for images, public through the custom domain `images.lifeforall-europe.org`.
- [ ] Private R2 bucket for backups, with a lifecycle rule that deletes copies older than 12 weeks.
- [ ] R2 API tokens, one per job: the API (images bucket, read and write) and the backup Action
      (backups bucket only; R2 has no write-only permission).
- [ ] Workers KV namespace for the API cache.
- [ ] Documentation site (see [Documentation site](#documentation-site)): connect the `LFAE.Docs`
      repository with Workers Builds, custom domain `docs.lifeforall-europe.org`, and a Cloudflare
      Access application in front of it (free Zero Trust plan, up to 50 people) that lets in only
      the listed emails, with a one-time code sent by email. Cloudflare may ask for a card for Zero
      Trust too.

**4. Code in `dev-deploy` (code)**

- [ ] GraalVM native image (Spring Boot AOT) with the hints Spring Security, the OAuth2 client and
      Spring Session need. Test login and sessions on the native build, not only on the JVM.
- [ ] Dockerfile for the native image.
- [ ] Production configuration: database URL and credentials from the environment, forwarded
      headers (so login redirects use `lifeforall-europe.org`, not the `run.app` address), secure
      cookies.
- [ ] _Decide:_ only the Worker can reach Cloud Run (e.g. a shared secret header the API checks),
      or Cloud Run stays open and relies on the API's own security.
- [ ] _Decide:_ secrets in Secret Manager (6 secret versions free per month) or as Cloud Run
      environment variables.
- [ ] Deploy Action: tests → native build → start it and check it answers → push to Artifact
      Registry → deploy to Cloud Run. Started by hand until going live, then on every push to
      `main`. Deploys through Workload Identity Federation (no service account key stored in
      GitHub).
- [ ] Artifact Registry repository in `europe-west1` with a cleanup policy keeping the last 3
      images.
- [ ] Weekly Actions: call `POST /api/internal/housekeeping` with its token, straight to Cloud
      Run's address (the Worker doesn't forward `/api/internal/**`); `pg_dump` into the backups
      bucket. Both also runnable by hand (`workflow_dispatch`), with one retry.
- [ ] Generate the housekeeping token (`openssl rand -base64 32`) and store it in Cloud Run and in
      GitHub's secrets. To rotate it, change both.
- [ ] If the repository is public, GitHub turns off scheduled workflows after 60 days without
      commits (it emails a warning first): re-enable them from the Actions tab. Note it in the "what
      to do if…" guide.
- [ ] GitHub repository secrets for these Actions (Google identity provider and service account,
      Neon connection string for `pg_dump`, R2 backup token, housekeeping token).
- [ ] The "what to do if…" guide, and update `CLAUDE.md` (the API is deployed).

**5. Code in `LFAE.Client`, its own branch (code)**

- [ ] The Worker forwards `/api/**` to Cloud Run and passes cookies and the original host. It
      answers 404 to `/api/internal/**`, so those endpoints aren't reachable from the website.
- [ ] KV cache for public answers, invalidated when a write passes through the Worker; KV binding
      in `wrangler.jsonc`.
- [ ] Production `API_BASE_URL` (today `null`).
- [ ] While rendering, the Worker asks for `/api/churches` at its own address (C.10): check that it
      reaches Cloud Run, or give the server the API's own address. The browser only reuses that
      answer if both ask for the same URL (`HTTP_TRANSFER_CACHE_ORIGIN_MAP` covers different ones).
- [ ] Update the client's `CLAUDE.md` (no backend deployed → deployed).
- [ ] Privacy policy: the dashboard's Google sign-in and the new providers (Google Cloud, Neon,
      Cloudflare R2). Legal text isn't written by us: send the change to Isaac (see the client's
      `CLAUDE.md`).

**6. First deploy and checks (manual)**

- [ ] Cloud Run service in `europe-west1`: minimum 0 instances, a low maximum (e.g. 2) so a traffic
      spike can't cost money, its secrets and `LFAE_BOOTSTRAP_OWNER_EMAIL` (Isaac's personal Google
      account).
- [ ] Run the deploy Action. Flyway creates the schema in Neon.
- [ ] Sign in as Isaac, check `/api/me`, make João an owner, João signs in.
- [ ] Run the housekeeping and backup Actions by hand once. Download the copy from R2 and restore it
      into a local database once, to know the backup works.
- [ ] DBeaver against Neon (`sslmode=require`), and disconnect after.
- [ ] Cloudflare dashboard: SSR CPU time per request. Over 10 ms → Workers Paid (5 $/month, Isaac).
- [ ] Neon and Google Cloud usage after the first week, and the budget alert is set.

**7. Going live (manual, with the final PR into `main`)**

- [ ] **Reset the Neon database** before going live: migrations are still edited until the final
      PR, so a database created by an earlier version fails Flyway's checks. The first owner is
      created again from the variable.
- [ ] Merge into `main`; the Worker serves `lifeforall-europe.org` with the API behind it.
- [ ] **Only `main` from here on** (Isaac, 2026-12-26), right after the merge:
  - GitHub's default branch goes back to `main`: `gh repo edit Teran093/LFAE.Api --default-branch main`.
  - Google accepts deploys only from `main`. In Cloud Shell:

    ```bash
    gcloud iam workload-identity-pools providers update-oidc lfae-api --project=PROJECT_ID \
      --location=global --workload-identity-pool=github \
      --attribute-condition="assertion.repository_id == '1354962732' && assertion.ref == 'refs/heads/main'"
    ```

  - The same condition in `scripts/setup-google-cloud.sh`, and `deploy.yml` also runs on every push
    to `main`.
- [ ] Remove the `…run.app` redirect URI from the OAuth client.
- [ ] Once the domain is in Cloudflare: `images.lifeforall-europe.org` on the bucket `lfae-images`, and
      `LFAE_IMAGES_BASE_URL` in Cloud Run (LFAE.Docs, `deploying.md`). Then turn off its `r2.dev` address.
- [ ] Move the email off Hostinger: export the stored mail, set up the new service (Cloudflare Email
      Routing to receive, _decide_ the mailbox it forwards to (`conferenciaseuropeias@gmail.com` is
      the natural one); send as `staff@` through Resend's
      SMTP, or Zoho Mail), update MX, SPF and DKIM. Check that a message to `staff@` arrives and a
      reply leaves.
- [ ] Turn off the Hostinger hosting's automatic renewal (before 2027-04-04); keep the domain
      renewing (2027-04-10).

### Documentation site

Decided 2026-12-02 (Isaac): a private, user-friendly site for two audiences, in separate sections.

- **Starlight** (Astro's documentation tool): search, sidebar, dark mode, Markdown pages. Built with
  pnpm like the client.
- **Its own repository, `LFAE.Docs`**, holding all the pages. No tokens between repositories: when
  an API or client PR changes something worth documenting, a companion PR in `LFAE.Docs` updates the
  pages, reviewed together. `CLAUDE.md` and `README.md` stay in each code repository (for working on
  the code); the site explains, and links to the code where useful.
- **Published on merge to `main`** by Cloudflare Workers Builds (like the client): no secret stored in
  GitHub. Served on `docs.lifeforall-europe.org` behind Cloudflare Access, so only listed emails get
  in. Owners keep that list by hand in Cloudflare; it's separate from the dashboard's users.
- No AI on merge: the Claude Code GitHub Action is paid per use. Pages are written during the work,
  in the PRs.
- **Sections:**
  - **Dashboard guide**, for the people who use it, with no technical words: signing in, what each
    role can do, and one page per task (add an event, upload photos…) with screenshots. Written as
    each dashboard feature is built.
  - **Developers:** architecture, running everything locally, the API (security, errors, data),
    the client, deployment and the "what to do if…" guide. **The decisions in this file move there
    before it's deleted**, so they aren't lost with it.
- Set up before `dev-users` starts, so its PR already comes with its pages.

### Contacts

- **Consent for the current church contacts has been given** (2026-12-02). They are recorded with
  the date they're entered and a note like "Consent given before the website".
- **One generic `consents` table, no consent module yet** (2026-12-02):
  - Columns: `id`, `purpose`, `given_at` (when the person gave it), `note` (how, or where the proof is kept: "Signed form, Torres Vedras office folder"), `recorded_at`, `recorded_by` (the user who recorded it) and `withdrawn_at` (nullable).
  - `purpose` is a closed list; today only `church_contact`. Not every use of personal data needs consent (GDPR has other legal bases, e.g. event sign-ups), so this table doesn't cover those.
  - One FK column per target (today only `church_id`), with a check that matches it to the `purpose`. Not `target_type` + `target_id`, which can't have foreign keys.
  - A church's contact (name, email or phone) requires a current consent (the latest row not withdrawn); the API rejects it otherwise. Changing the email or phone adds a new row; fixing a typo in the name doesn't.
  - Removing a contact deletes its data from the church and sets `withdrawn_at`, so there is a record that it was published with permission and when it stopped.
  - Managed where it's used (inside the church form). Nothing of it is shown on the public site.
  - Later: a central "Consents" page once there are 2–3 purposes (it will also need who gave each consent, to answer GDPR access requests), and optional proof files (PDF or image) once the dashboard has login, in their own table and never served publicly.
  - How long to keep proof after a withdrawal: ask whoever handles data protection for the ministry.

## To tell João

- **Signing in to the dashboard locally (from part 3.5):**
  - Isaac adds João's Google account as a test user of the dev OAuth client (Google Auth Platform
    → Audience → Test users). Without it Google refuses him before the API is reached.
  - Isaac passes him the client id and secret through the password manager; he puts them in his own
    `.env` (`GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`). The client is the same for both: its
    redirect URI is `localhost:4200`, which works on any machine.
  - Passing Google is not enough: `LoginService` then applies our rules, and if his email isn't in
    his local `users` table the login ends in `no_access`. Step 5 solves it: each developer puts
    their own email in `LFAE_BOOTSTRAP_OWNER_EMAIL` in their `.env`.

## Ideas for later

- **Missing translations, as a quiet warning** (Isaac, 2026-12-14). The dashboard points out what
  is left to translate, without blocking anything or nagging, and only where it matters in context:
  - An event in Spain with its texts in Spanish, Portuguese and English is complete; a missing German
    text is not worth a warning.
  - What does deserve one is an inconsistency: the event is translated into 3 languages but has
    invitation letters in only 2 of them.
  - To design once events and invitation letters exist: which languages count for each item (its
    country's languages plus English? the ones it is already translated into?), where the warning
    shows (a small badge in the list, a line in the form) and whether a summary page lists them all.
  - The tables already support it: every translation is a row per language, so "missing" is a query.

## Open questions

- João is checking whether the ministry has nonprofit status. Nothing is planned around it.

## Archived work (reference only)

| Tag                        | Repository  | Content                                                                 |
| -------------------------- | ----------- | ----------------------------------------------------------------------- |
| `archive/api-events`       | LFAE.Api    | `main` before the revert, with the whole events feature.                |
| `archive/api-countries`    | LFAE.Api    | `GET /api/countries?lang=` (closed PR #1).                              |
| `archive/dashboard-events` | LFAE.Client | Dashboard pages to list, create, edit and delete events (closed PR #3). |

To look at a file: `git show archive/api-events:<path>`. To bring a commit back: `git cherry-pick <commit>`.

## Local setup after pulling this branch

The scripts changed, so an existing local database no longer matches them and Flyway fails on startup.
Every clone has to recreate it:

```bash
git fetch --prune && git switch dev-api-restructure   # was dev-revert-events
docker compose down -v   # deletes the database volume
docker compose up -d
./mvnw clean test        # clean: target/ may still hold the deleted V3 script
```

## Before merging

- [ ] Move the decisions to the developers' section of `LFAE.Docs`, then delete this file.
- [ ] In `dev-deploy`, before the first production deploy: Google Cloud project (OAuth client and Cloud Run) owned by a ministry account, with Isaac and João as owners; swap the client id and secret in the configuration.
- [ ] Before 2027-04-04: turn off the Hostinger hosting's automatic renewal (see [Deployment](#deployment)).
- [ ] Every clone recreates its local database (see above).
- [ ] From the merge on, applied migrations are never edited again: changes go in new scripts (`V3`, `V4`…), as `CLAUDE.md` says.
