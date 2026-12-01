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
