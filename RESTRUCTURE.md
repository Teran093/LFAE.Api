# Restructure notes (`dev-revert-events`)

> **Temporary file: delete it before merging this branch into `main`.**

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
- **Location:** city and country are required. Address and map position are optional: some churches meet in homes.
- **Contact:** optional. If a church has its own contact, it comes first. If it doesn't, the ministry's contact is shown.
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

- **Church names in the translations table**, required in the default language, with the usual fallback. A name that is the same everywhere ("CODE – Torres Vedras") is entered once.
- **Coordinates as two columns:** `latitude NUMERIC(8,6)` and `longitude NUMERIC(9,6)`, with range checks, both set or both empty.
- **Readable URLs:** a UUID as the internal id plus a unique `slug` for the URL (`/churches/torres-vedras`).
- **Images stored in PostgreSQL** behind a storage interface, served at a stable URL (`/api/images/{id}`). Deleting a church deletes its images in the same transaction. One cover image plus one gallery; each image has alt text and an optional caption ("Youth meeting"). The dashboard converts uploads to WebP and strips their metadata in the browser.
- **Branches:** one branch per module created from this one, merged back here once tested (through a PR into this branch), and a final PR of everything into `main`.

## Open questions

- Do rented venues repeat often? If so, a `venues` table could make sense. For now there is none.
- Map library: the client's `CLAUDE.md` forbids Leaflet and map requests to third parties. Changing that is a decision about the client and its privacy policy.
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
docker compose down -v   # deletes the database volume
docker compose up -d
./mvnw clean test        # clean: target/ may still hold the deleted V3 script
```

## Before merging

- [ ] Delete this file.
- [ ] Every clone recreates its local database (see above).
- [ ] From the merge on, applied migrations are never edited again: changes go in new scripts (`V3`, `V4`…), as `CLAUDE.md` says.
