# LFAE.Api

REST API for **Life For All Europe (LFAE)**, an evangelical Christian ministry with churches across Europe. It serves the public website and the private dashboard of the Angular front end in the sibling repository [../LFAE.Client](../LFAE.Client) (read its `CLAUDE.md` for the product context).

Stack: Spring Boot 4.1 (Spring MVC), Java 25, Maven (wrapper), Spring Data JPA (Hibernate), Bean Validation, PostgreSQL 18, Flyway.

## Commands

- `docker compose up -d`: start PostgreSQL (`lfae-db`, `localhost:5432`, database `lfae`, user `lfae_admin`).
- `./mvnw spring-boot:run`: run the API on http://localhost:8080. The front end's dev proxy forwards `/api/**` there.
- `./mvnw test`: run the tests. They need the database running: `contextLoads()` and the `@DataJpaTest` repository tests use the local PostgreSQL (each test rolls back). Service tests are plain Mockito unit tests ([LanguageServiceTest](src/test/java/com/lfae/api/services/LanguageServiceTest.java) is the reference).
- `./mvnw package`: build the jar into `target/`.

The database password comes from `DB_PASSWORD` in a `.env` file at the repository root (git-ignored). Both `docker-compose.yml` and `application.properties` read it. Never commit `.env` or print its values.

## Architecture

```
src/main/java/com/lfae/api/
  controllers/        @RestController classes, all under /api/<resource>
  services/           business rules and transactions
  repositories/       Spring Data JPA interfaces
  models/entities/    JPA entities (tables)
  models/dto/         request and response records
  exceptions/         AppException hierarchy + GlobalExceptionHandler
src/main/resources/
  application.properties
  db/migration/       Flyway scripts (V<n>__<description>.sql)
```

The flow is controller → service → repository. Controllers only map HTTP and validate input (`@Valid`). Services hold the rules. Entities never leave the service layer: controllers receive and return DTO records.

[LanguageController](src/main/java/com/lfae/api/controllers/LanguageController.java) → [LanguageService](src/main/java/com/lfae/api/services/LanguageService.java) → repositories is the reference pattern for a new resource.

### Database and migrations

- **Flyway owns the schema.** `spring.jpa.hibernate.ddl-auto=validate`: Hibernate only checks that entities match the tables. Every schema change is a new `V<n>__<description>.sql` script.
- **Never edit a migration that has already been applied**: Flyway's checksum fails on startup. Add a new script instead.
- Rules that must hold no matter who writes the data (format checks, uniqueness, foreign keys) go into the database as constraints too, not only into the services.
- `spring.jpa.open-in-view=false`: lazy relations must be loaded inside the service transaction (or read through a DTO projection query).

### Translations

Translatable data uses a main table plus a `*_translations` table with one row per language (`language_code` is `VARCHAR(2)` with a `^[a-z]{2}$` check and a FK to `languages`):

- `languages` (ISO 639-1, lowercase, e.g. `es`) + `language_translations`. Exactly one language has `is_default = true` (partial unique index).
- `countries` (ISO 3166-1 alpha-2, uppercase, e.g. `ES`) + `country_translations`. Read-only: `GET /api/countries?lang=`.
- `events` + `event_translations` (name, description, invitation letter).

Public read endpoints take an optional `lang` parameter:

- **Always resolve it with [DisplayLanguageResolver](src/main/java/com/lfae/api/services/DisplayLanguageResolver.java)**: the requested language if it's valid and active, otherwise the default one. Parse codes from clients with `LanguageCodes.normalize()`.
- The query returns the texts already translated, with a JPQL constructor expression (`LanguageDto`, `TranslatedEventRow`).
- Content (events, churches…) falls back to the **default language's translation** when the requested one is missing, and the DTO says which language it came in (`contentLanguage`), so the client can mark it with a `lang` attribute. Name and description always come from the same translation: never `coalesce` field by field. See [EventRepository](src/main/java/com/lfae/api/repositories/EventRepository.java).

### Error handling

Errors are RFC 7807 `ProblemDetail` responses built by [GlobalExceptionHandler](src/main/java/com/lfae/api/exceptions/GlobalExceptionHandler.java). Each one has `title` and `code` (the same machine-readable code), `detail`, `timestamp`, and for validation errors `fieldErrors` (`{ field: message }`).

**The front end depends on this shape**: its `error.interceptor.ts` reads `code`, `detail` and `fieldErrors` and maps `code` to translated messages (`ERROR_I18N_KEYS`). When you add an error code, tell the developer that the client needs the mapping too.

- Throw `ResourceNotFoundException` (404, `RESOURCE_NOT_FOUND`) or `BusinessValidationException` (400, with a specific `UPPER_SNAKE_CASE` code such as `DEFAULT_LANGUAGE_MUST_BE_ACTIVE`).
- For another status, extend `AppException`. Don't return `ResponseEntity` errors by hand from controllers.
- Database constraint violations become 409 `DATA_INTEGRITY_VIOLATION`; anything unexpected becomes 500 `INTERNAL_SERVER_ERROR` (logged, details hidden from the client).

## Current status

- Languages: `GET /api/languages?lang=&onlyActives=true` and `PUT /api/languages/{code}` (`{ active, isDefault }`, 204).
- Countries: `GET /api/countries?lang=` (every country, named in that language, sorted by name).
- Events, public: `GET /api/events?lang=` (active events that haven't ended, soonest first) and `GET /api/events/{id}?lang=`. Dates are returned in the event's own time zone (`OffsetDateTime`).
- Events, dashboard: `GET`/`POST /api/admin/events` and `GET`/`PUT`/`DELETE /api/admin/events/{id}`, with every translation (`translations: { "en": { name, description } }`). Dates are wall-clock `LocalDateTime` in the event's `timeZone` (IANA), both ways. `PUT` replaces the whole event; the default language's translation is required. Error codes: `EVENT_INVALID_DATES`, `EVENT_INVALID_TIME_ZONE`, `EVENT_DEFAULT_TRANSLATION_REQUIRED`, `UNKNOWN_LANGUAGE`, `UNKNOWN_COUNTRY`.
- Dashboard endpoints live under `/api/admin/**`, so Spring Security can protect them with one rule.
- Event streams (YouTube…) are a draft in [docs/drafts/event_streams.sql](docs/drafts/event_streams.sql), kept out of `db/migration` on purpose. It gets the next free version when it's implemented.
- Churches, invitation letters and offerings don't exist yet.
- There is no authentication: Spring Security isn't a dependency yet. The dashboard endpoints must be protected before going live.
- `postman/` has the Postman workspace folders, still empty.

## Conventions

- Constructor injection with `private final` fields; no field `@Autowired`.
- DTOs are Java `record`s. Request records validate with `jakarta.validation` annotations and boxed types (`@NotNull Boolean`) so a missing field fails validation instead of defaulting to `false`.
- Services are `@Transactional(readOnly = true)` at class level; write methods add `@Transactional`.
- REST: plural resource paths (`/api/languages`), natural keys in the path when the resource has one (`/{code}`), `204 No Content` for updates without a body.
- Normalize codes received from clients (`"ES"`, `" es "`, `"es-ES"` → `"es"`) before querying.
- Domain names in English, matching the client: `language`, `country`, `church`, `event`, `invitationLetter`, `offering`.
- All code, comments, JavaDoc, SQL comments, commit messages and API messages are in English.
- Comments are short and explain **why**, not what. Add a one-line JavaDoc to public classes and to methods whose purpose isn't obvious.
- Commits use Conventional Commits, e.g. `feat(languages): add update endpoint`, `chore(flyway): add countries migration`.
