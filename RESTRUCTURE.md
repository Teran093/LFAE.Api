# Restructure notes (`dev-api-restructure`)

> **Temporary file: delete it before merging this branch into `main`.**
>
> It holds every decision of the restructure, so the work can continue from any machine or
> session. Record new decisions here as they are taken.

## Where we left off (2026-12-01)

- Nothing of the churches module has been written yet: no branch, no migration, no code.
- **Next step:** confirm the [proposals](#proposals-awaiting-confirmation), then create
  `dev-churches` from this branch and start with the schema (`V3`).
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

### Order and scope

- **Churches first, events after.** Events depend on churches (an event can take place at one), not the other way round.
- **API only for now.** The client is adapted once the API is reviewed and approved.
- **Churches are entered by hand** from the dashboard. Migrations don't seed church data.

### Churches

- **Work and mission centres are churches**, told apart by a `type` column (`church` / `mission_center`).
- **Location:** city and country are required. Address and map position are optional: some churches meet in homes. A church without a map position shows up in lists and in the country filter, but has no marker on the map.
- **Contact:** optional (contact name, email, phone). If a church has its own contact, it comes first. If it doesn't, the API returns `null` and the client shows the ministry's contact (staff@lifeforall-europe.org).
- **Names** are written by the administrators, per language.
- **Meetings:** weekday and time. A church can have several, including weekly meetings of its own (not only the main service).
- **Meeting types are a catalog** (`meeting_types` + `meeting_type_translations`). Each meeting (`church_meetings`) belongs to one church and has a type, a weekday and a time, so "Youth meeting" is written and translated once for every church.
  - Meetings are managed inside each church in the dashboard. The type is picked from a dropdown that can also create a new type on the spot.
  - A small catalog page (like the languages one) translates and renames types. A type used by any church can't be deleted.

### Events

- **An event takes place at a church (`church_id`) or at its own place** (e.g. a rented venue), never both. A database check enforces it.
- **One location per event.** An event held in several places is entered as one event per place. Grouping them (an `event_series` table) is added only if it's ever needed.
- **The location shape is designed once**, in churches, and events reuse it.

## Proposals awaiting confirmation

- **Church names in the translations table**, required in the default language, with the usual fallback to it. A name that is the same everywhere ("CODE – Torres Vedras") is entered once; a descriptive one ("Church in Gijón") can be translated.
- **Coordinates as two columns:** `latitude NUMERIC(8,6)` and `longitude NUMERIC(9,6)`.
  - Exact decimals (what the admin typed, no float rounding), about 11 cm of precision. They come out as JSON numbers, which any map library takes (`L.marker([lat, lng])` in Leaflet).
  - Range checks (-90..90, -180..180), and both set or both empty.
  - PostGIS only if "churches near me" searches are ever needed; it can be added from these columns.
- **Readable URLs:** a UUID as the internal id plus a unique `slug` for the URL (`/churches/torres-vedras` instead of `/churches/3f2a9c1e-…`). Generated from the city or the name, editable by admins; the dashboard warns that old links stop working.
- **Images stored in PostgreSQL** (bytes in their own table, so listing metadata doesn't load them):
  - No leftover files: deleting a church deletes its images in the same transaction.
  - No hosting lock-in (Cloudflare may not stay): they live wherever the database lives and are included in its backups.
  - Not throwaway: they are served at a stable URL (`/api/images/{id}`, with cache headers) behind a storage interface. Moving to R2, S3 or similar later only swaps that implementation; the URLs keep working.
  - Size is fine: about 15 churches × 10 WebP photos × 200 KB ≈ 30 MB.
  - Church images are not stored in the client.
  - One cover image (page headers show a single photo) plus **one gallery** that mixes photos of the church and of its meetings. Each image has alt text (required in the default language; describes the scene, never names people) and an optional caption ("Youth meeting"), both translatable.
  - The dashboard converts uploads to WebP and strips their metadata (GPS included) in the browser, before sending them. The API checks the type and size.
- **Branches:** one branch per module created from this one (`dev-churches`, then events…), merged back here through a PR into this branch once tested, and a final PR of everything into `main`.

## Open questions

- Do rented venues repeat often? If so, a `venues` table could make sense. For now there is none.
- Map library: Leaflet was suggested, but the client's `CLAUDE.md` forbids Leaflet and map requests to third parties (the overview map is an inline SVG, the street maps are images). Leaflet loads tiles from outside servers, which touches the privacy policy. A large change that undoes João's work: discuss it with him. The coordinates format doesn't depend on it.
- Publishing a person's phone or email as a church contact needs that person's consent.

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
- [ ] Every clone recreates its local database (see above).
- [ ] From the merge on, applied migrations are never edited again: changes go in new scripts (`V3`, `V4`…), as `CLAUDE.md` says.
