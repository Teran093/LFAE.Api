# Restructure notes (`dev-api-restructure`)

> **Temporary file: delete it before merging this branch into `main`.**
>
> It holds every decision of the restructure, so the work can continue from any machine or
> session. Record new decisions here as they are taken.

## Where we left off (2026-12-02)

- Nothing of the churches module has been written yet: no branch, no migration, no code.
- All proposals were confirmed on 2026-12-02. The module order changed: users first.
- The users and login design was decided on 2026-12-02 (see [Users and roles](#users-and-roles)).
- **Next step:** decide where to deploy the API and the database (see
  [Open questions](#open-questions)), then create `dev-users` from this branch and start with the
  schema (`V3`).
- The schema comes from the decisions below. The client's current church model
  (`LFAE.Client/src/app/core/models/church.ts`, static data in `core/services/church.service.ts`)
  was used as a reference for the fields; it is temporary and is not the target shape.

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
  - If `main` gets changes meanwhile (e.g. an urgent fix), they are brought into this branch before the next module's branch is created.

### Users and roles

- **Fixed roles in code** (2026-12-02), no configurable permission tables (5–15 users):
  - `owner` (Isaac and João, 2026-12-02): everything, including granting or removing `admin`. Nobody can remove an owner's role or delete their account. Two owners so the dashboard never depends on one person: only an owner can appoint admins.
  - `admin` (people the owners choose): all content, the catalogs (languages, countries, meeting types) and users, except owners.
  - `editor` (veterans): create, edit and delete churches, events and images. No users or catalogs.
  - `contributor` (teenagers): create and edit events. No deleting, no churches.
  - `church_manager` (church leaders and their assistants): edit only their own churches (`user_churches`, many to many), never create or delete them. Can create events for their churches: at most **3 upcoming events per church** (past events stop counting), set in the API configuration. The limit is per church, not per user, and events created by editors or admins don't count. The API answers with a clear error when it's reached. Accounts are created by an admin on request.
- **Technical settings get their own permission, not a role** (2026-12-02). If the dashboard ever has complex or risky settings (ones that could break the site), they are gated by a permission given to specific people, independent of the role. At first only Isaac has it, and he decides whether others (João included) can see or change those settings. Not built until such settings exist: then it's a column or a small table, nothing to redo.
- **Sign in with Google** (2026-12-02). Google only proves who the person is; our `users` table decides who can enter and with which role. An admin adds the person's email and role first; a valid Google account that isn't in `users` is rejected. Deactivating a user blocks them at once. People without Gmail can create a Google account with their usual email.
- **Session cookie, not JWT** (2026-12-02): Spring Security's Google login, sessions stored in PostgreSQL (Spring Session JDBC, so restarting the API logs nobody out), an `HttpOnly` cookie and Spring's CSRF protection. Deactivating a user deletes their sessions, so it takes effect at once.
  - A session ends after 8 hours without activity, and after 30 days at most.
  - The API is served on the same site as the website (e.g. `api.lifeforall-europe.org`) so the cookie works with `SameSite=Lax`. The exact domain is decided with the deploy.
  - "Sign out on every device" in each user's profile; admins can end any other user's sessions.
- **`users` table** (2026-12-02): `id` (UUID), `email` (unique; what admins add and what is matched on login), `google_subject` (Google's stable account id, filled on the first login, so a later email change in Google still matches), `display_name` (written by the admin, not taken from Google), `role` (one per user; church managers' churches go in `user_churches`), `active` (deactivate instead of delete, so the activity log keeps who did what), `last_login_at`, `created_at`, `created_by`. No Google photo (a request to Google for nothing) and no preferred language yet (added with the dashboard's i18n).
- **First owner:** on startup, if `users` has no owner, the API creates one from the `LFAE_BOOTSTRAP_OWNER_EMAIL` environment variable. Once an owner exists the variable is ignored. No email is written in the repository.
- **Tests don't use Google:** they mock a user with each role (Spring Security test support).
- **Google OAuth client:** Isaac's personal Google account for development. Before the first production deploy, create the Google Cloud project with a ministry account (see [Before merging](#before-merging)).
- **Safety net instead of fewer permissions:** a trash and an activity log (2026-12-02).
- **Trash:** churches and events have `deleted_at` and `deleted_by`; deleted records leave the public site and the dashboard's normal lists.
  - Owners and admins see the trash, where they restore records or delete them for good.
  - Anything in the trash for more than 90 days is deleted for good automatically, so unused personal data (church contacts) doesn't pile up. This applies only to deleted records: past events are never deleted, only hidden from the public site.
  - A deleted church's images stay while it's in the trash and go when it's deleted for good.
- **Activity log** (`activity_log`), written by the API itself: when, who (`user_id`), the action (`create`, `update`, `delete`, `restore`, `purge`, plus login and user actions), the target (type, id and its name at that moment, so the line still makes sense after a purge).
  - Logged: content changes (churches, events, images, meeting types); user changes (adding, deactivating, role changes, church assignments, ending someone's sessions); logins, including rejected ones.
  - No before/after values, so no copies of personal data end up there. Can be added if ever needed.
  - Owners and admins see an "Activity" page (filter by user, record type or dates) and a "History" tab on each church and event.
  - Nobody can edit or delete it from the dashboard, not even owners. Lines older than 2 years are deleted automatically.
  - Deactivated users' lines stay, which is why users are deactivated, not deleted.
- **Invitation letters** are managed by the event's church (church events) or by the conference's coordination team. They hold the names of the church leader or the coordinator, who always give consent.
- **Postponed: per-event assignments** (`event_managers`, user ↔ event). They would let someone manage one event's invitation letters (e.g. the 2027 conference team) without a global role, and expire with the event. Not built until the feature is confirmed; until then, conference letters are managed by editors and admins.

### Order and scope

- **Users first, then churches, then events** (users moved first on 2026-12-02). With users first, `recorded_by`, `created_by` and `updated_by` can be required from day one, and the dashboard endpoints and their tests are protected from the start. Events depend on churches (an event can take place at one), not the other way round.
- **API only for now.** The client is adapted once the API is reviewed and approved.
- **Churches are entered by hand** from the dashboard. Migrations don't seed church data.

### Churches

- **Work and mission centres are churches**, told apart by a `type` column (`church` / `mission_center`).
- **Location:** city and country are required. Address and map position are optional: some churches meet in homes. A church without a map position shows up in lists and in the country filter, but has no marker on the map.
- **Contact:** optional (contact name, email, phone). If a church has its own contact, it comes first. If it doesn't, the API returns `null` and the client shows the ministry's contact (staff@lifeforall-europe.org).
- **Names live in `church_translations`** (2026-12-02), like languages and countries, written by the administrators per language. The English
  name (the API's default language) is required, with the usual fallback to it. A name that is the
  same everywhere ("CODE – Torres Vedras") is entered once; a descriptive one ("Church in Gijón")
  can be translated.
- **Coordinates as two columns** (2026-12-02): `latitude NUMERIC(8,6)` and `longitude NUMERIC(9,6)`.
  - Exact decimals (what the admin typed, no float rounding), about 11 cm of precision. They come out as JSON numbers, which Leaflet takes directly (`L.marker([lat, lng])`).
  - Range checks (-90..90, -180..180), and both set or both empty.
  - PostGIS only if "churches near me" searches are ever needed; it can be added from these columns.
  - The dashboard accepts coordinates pasted from Google Maps ("39.091234, -9.258765") and splits them into the two fields.
- **Readable URLs** (2026-12-02): a UUID as the internal id plus a unique `slug` for the URL (`/churches/torres-vedras` instead of `/churches/3f2a9c1e-…`).
  - One slug for every language: the URL never changes with the language.
  - Generated from the city (or the name), editable by admins; the dashboard warns that old links stop working.
  - Format checked in the database: `^[a-z0-9]+(-[a-z0-9]+)*$`. Accents are removed when generating it ("Gijón" → `gijon`).
  - Two churches in the same city: the dashboard suggests one from the name (`madrid-centro`); the API rejects duplicates with a clear error.
  - The public endpoint looks churches up by slug (`GET /api/churches/{slug}`); dashboard endpoints use the UUID, so editing a slug breaks nothing there.
  - No redirects from old slugs for now (it would need a history table); added only if it's ever needed.
  - Whether events get slugs too (e.g. from the title) is decided with events.
- **Images stored in PostgreSQL** (2026-12-02):
  - No leftover files: when a church is deleted for good (from the trash, by hand or after 90 days), its images are deleted in the same transaction. No hosting lock-in: they live wherever the database lives and are included in its backups. Size is fine (about 15 churches × 10 photos × 200 KB ≈ 30 MB).
  - Served at a stable URL (`/api/images/{id}`) behind a storage interface. Moving to R2, S3 or similar later only swaps that implementation; the URLs keep working.
  - Generic tables that events can reuse: `images` (type, width, height, size), `image_data` (the bytes, so listing metadata doesn't load them), `image_translations` (alt text and caption per language) and `church_images` (`church_id`, `image_id`, `kind` = `cover` / `gallery`, `position` for the gallery order). Events add their own `event_images` later.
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

### Maps

- **Leaflet is allowed** (2026-12-02, agreed with João). It replaces the client's rule against
  Leaflet and third-party map requests. When the client is adapted:
  - Update the client's `CLAUDE.md` (it still forbids Leaflet).
  - The tile server receives the visitor's IP: name it in the privacy policy, or load the map only
    after the visitor asks for it (like Turnstile on the contact form).
  - Check the tile provider's usage policy (OpenStreetMap's public tiles don't allow heavy use).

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

## Open questions

- **Ask João:** will church leaders (and their assistants) get dashboard access (`church_manager`)?
  The design assumes yes until he answers.
- **Where to deploy the API and the database** (the old site was on Hostinger; the client is on
  Cloudflare Workers). Low budget, nothing enterprise. Every option, with prices and sources, is in
  [docs/deployment-options.md](docs/deployment-options.md). Summary (prices are rough, check them
  before deciding):
  - **A. A small VPS in the EU** (Hetzner, OVH or Hostinger's VPS), about 5–8 €/month, running the
    same Docker Compose as local (API, PostgreSQL 18, Caddy for HTTPS). Cheapest without limits,
    data stays in the EU. We maintain it: daily database backups sent off the server (Cloudflare
    R2's free 10 GB), automatic security updates, the API behind Cloudflare's proxy
    (`api.lifeforall-europe.org`, hides the server's IP), a free uptime monitor. João's security
    knowledge fits the server hardening (firewall, SSH keys only).
  - **B. Managed services** (API on Render, Koyeb, Fly.io…; database on Neon, Supabase…), about
    10–25 €/month for usable plans, almost no maintenance. Free plans put the API to sleep (Spring
    Boot takes about 30 s to wake up) and limit the database size.
  - Recommendation: **A**, unless nobody can look after a server.
  - **Ask João:** the monthly budget, and whether he and Isaac can maintain a server.
- **Where the website goes** (2026-12-02). Workers was only used to try the site; keeping it isn't
  required. Two paths, to discuss with João together with the budget:
  1. **Everything on the VPS:** Angular SSR on Node next to the API and the database (about 4 GB of
     RAM). The DNS stays at Hostinger (A records to the server; Caddy handles HTTPS). Needs porting
     the client's `server.ts` and the contact form from Workers to Node and updating its `CLAUDE.md`.
  2. **Website on Workers, API on the VPS** (recommended: the client is already built and tested
     for Workers, contact form included). The free plan's 10 ms of CPU per request is likely too
     little for Angular SSR, so plan for Workers Paid ($5/month); check the test deploy's logs for
     error 1102 to confirm. Needs the domain's DNS on Cloudflare (free): only the
     nameservers change, the domain stays registered at Hostinger, and the Hostinger mail keeps
     working if its records (MX, SPF, DKIM) are copied before switching. It also lets the API sit
     behind Cloudflare's proxy.
  - With path 1, the database backups go to another off-server storage instead of Cloudflare R2.
- **Ask João:** will the conference coordination team need its own access to invitation letters
  (per-event assignments, `event_managers`)?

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

- [ ] Delete this file.
- [ ] Before the first production deploy: Google Cloud project (OAuth client) owned by a ministry account, with Isaac and João as owners; swap the client id and secret in the configuration.
- [ ] Every clone recreates its local database (see above).
- [ ] From the merge on, applied migrations are never edited again: changes go in new scripts (`V3`, `V4`…), as `CLAUDE.md` says.
