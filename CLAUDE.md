# LFAE.Api

REST API for **Life For All Europe (LFAE)**, an evangelical Christian ministry with churches across Europe. It serves the public website and the private dashboard of the Angular front end in the sibling repository [../LFAE.Client](../LFAE.Client) (read its `CLAUDE.md` for the product context).

Stack: Spring Boot 4.1 (Spring MVC), Java 25, Maven (wrapper), Spring Data JPA (Hibernate), Bean Validation, PostgreSQL 18, Flyway, Spring Security 7 (Google sign-in through OAuth2 / OpenID Connect), Spring Session JDBC.

## Commands

- `docker compose up -d`: start PostgreSQL (`lfae-db`, `localhost:5432`, database `lfae`, user `lfae_admin`).
- `docker compose down -v`: delete the local database (its volume). Flyway recreates the schema on the next start.
- `./mvnw spring-boot:run`: run the API on http://localhost:8080. The front end's dev proxy forwards `/api/**` there.
- `./mvnw test`: run the tests (see [Tests](#tests)). They need the database running.
- `./mvnw package`: build the jar into `target/`.
- `scripts/smoke-native.sh`: build the production image (native, about 4 minutes) and check it against a throwaway PostgreSQL, as the deploy does. `--no-build` re-checks the last build. See [Native image](#native-image-production).
- `scripts/setup-google-cloud.sh`: prepare Google Cloud, once, from Cloud Shell. [deploy.yml](.github/workflows/deploy.yml) then deploys by hand from GitHub's Actions tab.
- `scripts/setup-weekly-jobs.sh`: prepare the weekly Action ([weekly.yml](.github/workflows/weekly.yml): backup, then housekeeping), once, from Cloud Shell. `scripts/backup-database.sh` makes the copy and restores it to check it. This repository's logs are public: neither may print a row or the database's address.

Settings and secrets come from a `.env` file at the repository root (git-ignored). [.env.example](.env.example) lists every variable the API reads, with what it's for. Both `docker-compose.yml` and `application.properties` read `.env`. Never commit `.env` or print its values: when checking it, look at the keys only.

To sign in locally, run the client too (`pnpm start` in LFAE.Client) and open `http://localhost:4200/api/oauth2/authorization/google`, never the API's `8080` (see [README.md](README.md)).

## Architecture

```
src/main/java/com/lfae/api/
  controllers/        @RestController classes, all under /api/<resource>
  services/           business rules and transactions
  repositories/       Spring Data JPA interfaces
  models/entities/    JPA entities (tables)
  models/dto/         request and response records
  exceptions/         AppException hierarchy + GlobalExceptionHandler
  security/           SecurityConfig (every access rule), Google sign-in, session filters
  config/             beans and startup jobs: Clock, the first owner, image storage, native image hints
  storage/            image files: ImageStorage (a local folder, or R2 in production), ImageFiles, ImageUrls
  utils/              small static helpers (LanguageCodes, Slugs, Texts, Translations): read them before writing a new one
src/main/resources/
  application.properties
  db/migration/       Flyway scripts (V<n>__<description>.sql)
src/test/java/com/lfae/api/
  support/            @WithLfaeUser and TestUsers (a signed-in user), TestSessions (a real session),
                      TestImages, ImageTestBeans and InMemoryImageStorage (photos without files)
src/test/resources/config/
  application.properties   test-only overrides (lfae_test, placeholder Google values)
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
- `countries` (ISO 3166-1 alpha-2, uppercase, e.g. `ES`) + `country_translations`.
- `churches`, `meeting_types`, `events` and `images` (alt text, caption), each with its `*_translations`.

**For a new translated resource, copy the churches:**

- **Tables:** the texts are nullable, with a "not blank" check each and one row per language (unique `(owner, language_code)`). The entity's translation class implements [Translation](src/main/java/com/lfae/api/models/entities/Translation.java); the owner keeps them in a `@OneToMany(cascade = ALL, orphanRemoval = true)` list.
- **Writing** (the dashboard sends every language in one list): [Translations.sentByLanguage](src/main/java/com/lfae/api/utils/Translations.java) drops empty entries and refuses a repeated language (`DUPLICATE_LANGUAGE`). **The name in the default language is required** (its own `<RESOURCE>_NAME_REQUIRED` code). A language left out is deleted. **Edit existing rows in place**, never delete and re-add them: Hibernate inserts before it deletes, so the unique `(owner, language_code)` would clash. A save that changes nothing logs nothing.
- **Reading on the website:** the language from `DisplayLanguageResolver`, then `Translations.pick(..., lang, defaultLang, text)` for each text; it falls back on its own, so a city in Spanish and a name only in English both show.
- **Reading in the dashboard:** every row as stored, sorted by `Translations.defaultFirst`.
- **The activity log** names the resource in the default language. Only if that name is missing (older data) does it use another one: a last resort so a delete is never blocked, not a way around the rule.

Read endpoints take an optional `lang` parameter:

- **Always resolve it with [DisplayLanguageResolver](src/main/java/com/lfae/api/services/DisplayLanguageResolver.java)**: the requested language if it's valid and active, otherwise the default one. Parse codes from clients with `LanguageCodes.normalize()`.
- The query returns the texts already translated, with a JPQL constructor expression (`LanguageDto`). Follow this for every translatable resource.

### Error handling

Errors are RFC 7807 `ProblemDetail` responses built by [GlobalExceptionHandler](src/main/java/com/lfae/api/exceptions/GlobalExceptionHandler.java). Each one has `title` and `code` (the same machine-readable code), `detail`, `timestamp`, and for validation errors `fieldErrors` (`{ field: message }`).

**The front end depends on this shape**: its `error.interceptor.ts` reads `code`, `detail` and `fieldErrors` and maps `code` to translated messages (`ERROR_I18N_KEYS`). When you add an error code, tell the developer that the client needs the mapping too.

- Throw `ResourceNotFoundException` (404, `RESOURCE_NOT_FOUND`) or `BusinessValidationException` (400, with a specific `UPPER_SNAKE_CASE` code such as `DEFAULT_LANGUAGE_MUST_BE_ACTIVE`).
- For another status, extend `AppException`. Don't return `ResponseEntity` errors by hand from controllers.
- A rule broken by the current state (a taken email, the last owner) is a `ConflictException` (409) with its own code. Its message must not contain personal data.
- Database constraint violations become 409 `DATA_INTEGRITY_VIOLATION`; anything unexpected becomes 500 `INTERNAL_SERVER_ERROR` (logged, details hidden from the client).
- Spring's own 400s (an unknown enum value, a parameter that doesn't convert) carry `BAD_REQUEST`.

Codes the API answers today:

| Status | `code`                                                                                                                                              |
| ------ | --------------------------------------------------------------------------------------------------------------------------------------------------- |
| 400    | `VALIDATION_ERROR`, `BAD_REQUEST`, `DEFAULT_LANGUAGE_MUST_BE_ACTIVE`, `DEFAULT_LANGUAGE_REQUIRED`, `CHURCH_NAME_REQUIRED`, `UNKNOWN_COUNTRY`, `UNKNOWN_COUNTRY_CODE`, `COUNTRY_NAME_REQUIRED`, `UNKNOWN_LANGUAGE`, `DUPLICATE_LANGUAGE`, `CONTACT_CONSENT_REQUIRED`, `CONSENT_DATE_IN_FUTURE`, `MEETING_TYPE_NAME_REQUIRED`, `UNKNOWN_MEETING_TYPE`, `SAME_MEETING_TYPE`, `DUPLICATE_MEETING`, `EVENT_TITLE_REQUIRED`, `UNKNOWN_CHURCH`, `IMAGE_ALT_REQUIRED`, `COVER_CAPTION_NOT_ALLOWED`, `IMAGE_NOT_WEBP`, `IMAGE_ANIMATED`, `IMAGE_HAS_METADATA`, `IMAGE_TOO_WIDE`, `IMAGE_TOO_LARGE` (a guard behind the 413) |
| 401    | `UNAUTHORIZED`: no valid session, or a wrong housekeeping token                                                                                     |
| 403    | `ACCESS_DENIED` (the role doesn't allow it), `CSRF_TOKEN_INVALID` (missing or stale CSRF token: reload and retry)                                   |
| 404    | `RESOURCE_NOT_FOUND`; `NOT_FOUND` for the housekeeping endpoint when it's switched off                                                              |
| 409    | `USER_EMAIL_TAKEN`, `EMAIL_MANAGED_BY_GOOGLE`, `OWNER_ROLE_IS_PERMANENT`, `CANNOT_DEACTIVATE_SELF`, `LAST_ACTIVE_OWNER`, `CHURCH_CHANGED`, `CHURCH_SLUG_TAKEN`, `CHURCH_SLUG_IN_TRASH`, `EVENT_CHANGED`, `EVENT_SLUG_TAKEN`, `EVENT_SLUG_IN_TRASH`, `EVENT_CHURCH_IN_TRASH`, `CHURCH_HAS_EVENTS`, `MEETING_TYPE_NAME_TAKEN`, `MEETING_TYPE_IN_USE`, `COUNTRY_EXISTS`, `COUNTRY_NAME_TAKEN`, `COUNTRY_IN_USE`, `GALLERY_FULL`, `GALLERY_CHANGED`, `DATA_INTEGRITY_VIOLATION` |
| 413    | `IMAGE_TOO_LARGE`: an upload over 2 MB, refused by Spring before any controller |
| 503    | `IMAGE_STORAGE_UNAVAILABLE`: a photo upload that R2 didn't take |

## Security

Dashboard users sign in with Google; the `users` table decides who gets in and with which role (`owner`, `editor`, `contributor`). Sessions are stored in PostgreSQL by Spring Session (`spring_session`), last 8 hours idle and 30 days at most. The full design, case by case, is in LFAE.Docs ("How sign-in works" and "Sign-in: technical guide").

- **Every access rule lives in [SecurityConfig](src/main/java/com/lfae/api/security/SecurityConfig.java)**, one `requestMatchers(method, path)` line per endpoint. Anything without a rule is refused (`anyRequest().denyAll()`).
- **A new endpoint needs its rule and a row in `ENDPOINTS` of [SecurityRulesTest](src/test/java/com/lfae/api/security/SecurityRulesTest.java)**. The test compares that table with every mapped endpoint, so forgetting the row fails the build.
- **The signed-in user:** take `@AuthenticationPrincipal LfaeUser user` in the controller and pass `user.id()` to the service. [LfaeUser](src/main/java/com/lfae/api/security/LfaeUser.java) only holds the id and role; read anything else from `users`. `CurrentUserFilter` already applies the current role and signs out deactivated users on each request.
- **Log every dashboard change in `activity_log`**: `activityLogRepository.save(ActivityLog.<factory>(actorId, …, now))` inside the service's transaction, with the target's name at that moment. Add a factory to [ActivityLog](src/main/java/com/lfae/api/models/entities/ActivityLog.java) for a new action (and the value to `chk_activity_action` in a migration).
- **The name in the default language is required when creating or editing**, and the activity line uses it. If the record has none (the default language changed after it was saved), the line uses another name it has (`Church.nameOrCity`, the meeting type's first name). That fallback is a last resort so the action isn't blocked, never a way around the rule: editing the record still requires the name.
- **The client words each line itself**, in LFAE.Client's `src/app/dashboard/activity-labels.ts`. A new action, target type or login rejection reason needs its entry there too (and the action in the client's `ActivityAction` type), or the Activity page shows a line without its sentence or noun. Say so in the pull request.
- **Ending someone's sessions** goes through `UserSessionService.endAllSessions`, which commits on its own. After a change that should end them, publish `UserAccessChanged` from a `@Transactional` method instead: the listener ends them only once the change is committed.
- **Times come from the injected `Clock`**, never `Instant.now()` alone, so tests can set the date.
- **Never:** `csrf.disable()` (writes need the `X-XSRF-TOKEN` header, which Angular sends by itself); a `GET` that changes data; logging emails, tokens or an exception's message from security code (`InvalidCsrfTokenException`'s holds the token): log the exception's type.
- `POST /api/internal/housekeeping` is for machines: no session, no CSRF, its own token (`LFAE_HOUSEKEEPING_TOKEN`). It deletes activity lines older than 2 years and expired sessions.
- **Only the Cloudflare Worker reaches the API in production:** [WorkerSecretFilter](src/main/java/com/lfae/api/security/WorkerSecretFilter.java) answers 403, before the session or the database, to any request without `X-LFAE-Worker-Secret` (`LFAE_WORKER_SECRET`), except the housekeeping call. Empty locally and in the tests, so it lets everything through.

## Native image (production)

Production runs the API as a GraalVM native image (starts in under a second, about 100 MiB), built by the two-stage [Dockerfile](Dockerfile) with no GraalVM on anyone's machine.
The whole deployment (native image, Cloud Run, Neon, the Worker in front) fits today's traffic and free plans; it may move to paid plans or other platforms later, and parts of it would then change or go away. `RESTRUCTURE.md` ("Provisional by design") explains. It is configured by [application-prod.properties](src/main/resources/application-prod.properties) (`SPRING_PROFILES_ACTIVE=prod`), which reads everything from the environment.

- **GraalVM only keeps what it can see when compiling.** Anything a library reaches by reflection, serialization or as a resource file must be registered in [NativeHints](src/main/java/com/lfae/api/config/NativeHints.java). A missing one fails at runtime with an error naming the class (`MissingReflectionRegistrationError`, `SerializationConstructorAccessor class not found`…): add it there.
- **Entities are enhanced at build time** (`hibernate-maven-plugin` in the pom): the native image can't make Hibernate's proxy classes at runtime, so without it every lazy relation fails with `BytecodeProvider is 'none'`. Maven enhances `target/classes` before the tests, so they run on the same classes; running the API from an IDE that compiles by itself may use plain ones (still fine in the JVM).
- **The session is Java-serialized.** If what the session holds changes (a new field in `LfaeUser`, another object in the session), [NativeHintsTest](src/test/java/com/lfae/api/config/NativeHintsTest.java) fails and lists the classes to register.
- **JSON in and out of controllers** is registered by Spring itself, but only for `@RequestBody`, `@RequestPart` and what a method returns. [ControllerJsonHintsTest](src/test/java/com/lfae/api/config/ControllerJsonHintsTest.java) checks every record and every `@JsonValue`/`@JsonCreator` reached from an endpoint, so don't read JSON by hand from a `String` in a controller.
- **Run `scripts/smoke-native.sh` before merging** a change to security, the session, entities (a new id type or relation), a new library or `application-prod.properties`. The deploy Action runs it too and stops before deploying if it fails.
- A new required production variable goes in `application-prod.properties` as `${NAME}` (no default, so a missing one stops the start), in [.env.example](.env.example), and in the Cloud Run variables.
- Harmless at startup: Flyway's `Unable to scan location: /db/migration (unsupported protocol: resource)`. Spring Boot gives Flyway a scanner that works in native images.

## Tests

- `./mvnw test` uses its own database, **`lfae_test`**, never `lfae`: [src/test/resources/config/application.properties](src/test/resources/config/application.properties) overrides the URL and Flyway builds it. A new Docker volume creates it ([docker/initdb](docker/initdb)); on an older one, create it once: `docker exec lfae-db psql -U lfae_admin -d lfae -c "CREATE DATABASE lfae_test OWNER lfae_admin"`.
- Tests that touch the database are `@Transactional`, so each one rolls back. A test that needs a commit (Spring Session, an `AFTER_COMMIT` listener) empties its tables itself after checking it's on `lfae_test`, like [SessionIntegrationTest](src/test/java/com/lfae/api/security/SessionIntegrationTest.java).
- What a rollback can't show (Tomcat's upload limits, files deleted after a real commit) is tested against the real server: `@SpringBootTest(webEnvironment = RANDOM_PORT)`, a real session from `TestSessions`, and the tables emptied at the end, like [ChurchImageServerTest](src/test/java/com/lfae/api/controllers/ChurchImageServerTest.java).
- Signed in: `@WithLfaeUser(role = Role.OWNER)` on a `@Transactional` test. It saves a real user, which `CurrentUserFilter` needs; Spring's `@WithMockUser` doesn't work here.
- spring-security-test's `csrf()` swaps the app's CSRF store for a session-based one for as long as the Spring context lives: a test class that uses it needs `@DirtiesContext`.
- Database constraints are tested with plain SQL inserts ([UserAndActivityConstraintsTest](src/test/java/com/lfae/api/repositories/UserAndActivityConstraintsTest.java)), so the entities' own normalization can't hide a missing one. Plain service rules can be Mockito unit tests ([LanguageServiceTest](src/test/java/com/lfae/api/services/LanguageServiceTest.java)).
- Test data uses `example.com` emails only.

## Current status

- Languages: `GET /api/languages?lang=&onlyActives=true` (public) and `PUT /api/languages/{code}` (`{ active, isDefault }`, 204; owners only). Each change is one line in `activity_log` (`activate`, `deactivate` or `default_change`) with the language's name in the default language; the client names it from its code instead.
- Dashboard users and sign-in: Google sign-in, `GET /api/me`, `POST /api/logout`, `POST /api/me/sessions/revoke`, the users endpoints under `/api/dashboard/users`, the activity page (`GET /api/dashboard/activity`) and the weekly housekeeping endpoint. The client's login page, Users and Activity pages use them.
- Countries have the migration, seed data and entities.
- Countries: `GET /api/countries?lang=` (public): code and name, sorted by name, default-language name where one is missing. Under `/api/dashboard/countries` (signed-in users read) the list with every name and its church count, one country with the churches in it (the trash included), and `/available` (the ISO codes not added yet, from `Locale.getISOCountries`). Owners add countries (`POST`, 201): a real ISO code, a default-language name, no name another country has in that language; `PUT /{code}` replaces the names with the same checks (the code never changes); `DELETE /{code}` (204) only when no church or event uses it, the trash included (409 `COUNTRY_IN_USE`).
- Churches: `GET /api/churches?country=&lang=` and `GET /api/churches/{slug}` (public); under `/api/dashboard/churches` the list, one church, `slug-suggestion`, create, edit and move to the trash (owners and editors write, contributors read); `/trash` lists, restores and deletes for good (owners), and the weekly housekeeping deletes churches 90 days in the trash. A contact needs a current consent (`consents`, kept 2 years after it ends).
- Meeting types: `/api/dashboard/meeting-types` (owners and editors create; only owners rename, replace or delete).
- Church photos (events have only a cover, see below): `/api/dashboard/churches/{id}/images` and `/gallery` (owners and editors). How they are stored is explained step by step in [docs/images.md](docs/images.md). Production keeps them in Cloudflare R2 (`R2ImageStorage`), and the weekly housekeeping deletes files without a row (`ImageSweepService`): the bucket is only for the API's files.
- Events (see "Events" in `RESTRUCTURE.md`): `GET /api/events?lang=` and `GET /api/events/{slug}` (public) answer only what is published, not in the trash and not over yet; a day ends when it does in Portugal (`EventDays`). Under `/api/dashboard/events`, every signed-in user (contributors too) lists, creates and edits them; a new one is a draft until `PUT /{id}/published`. The cover is at `/{id}/cover` (rules shared with the churches' photos in `ImageService`), and `POST /{id}/duplicate` makes a draft on other days. Owners and editors move them to the trash; `/trash` lists, restores and deletes for good (owners), and the housekeeping after 90 days. A church with events not over yet can't be trashed: whatever puts an event at a church locks the church's row first (`findWithLockByIdAndDeletedAtIsNull`). A church deleted for good leaves its place to its past events. A first version is archived in the git tag `archive/api-events`, as a reference only.
- Invitation letters and offerings (the rest of the dashboard's scope) don't exist yet.
- Deployed on Cloud Run with Neon since 2026-12-26, by hand from GitHub's Actions tab ([deploy.yml](.github/workflows/deploy.yml)). LFAE.Docs explains how it works, how to do things and what to do when it breaks (`developers/deployment.md`, `cache.md`, `deploying.md`, `weekly-jobs.md` and `deployment-problems.md`): update them when the deployment changes. What is left (going live) is phase B in `RESTRUCTURE.md`.
- `postman/` has the Postman workspace folders, still empty.

## Conventions

- Constructor injection with `private final` fields; no field `@Autowired`.
- DTOs are Java `record`s. Request records validate with `jakarta.validation` annotations and boxed types (`@NotNull Boolean`) so a missing field fails validation instead of defaulting to `false`.
- Services are `@Transactional(readOnly = true)` at class level; write methods add `@Transactional`.
- REST: plural resource paths (`/api/languages`), natural keys in the path when the resource has one (`/{code}`), `204 No Content` for updates without a body.
- Normalize codes received from clients (`"ES"`, `" es "`, `"es-ES"` → `"es"`) before querying.
- **Reuse `utils/` before writing a helper:** read the folder when adding a feature, and use what is there (`Texts.trimToNull` for optional texts, `Texts.paragraphs` for descriptions, `LanguageCodes.normalize`, `Translations.pick`). A helper that two classes need goes there instead of a private copy in each.
- Domain names in English, matching the client: `language`, `country`, `church`, `event`, `invitationLetter`, `offering`.
- All code, comments, JavaDoc, SQL comments, commit messages and API messages are in English.
- Comments are short and explain **why**, not what. Add a one-line JavaDoc to public classes and to methods whose purpose isn't obvious.
- Commits use Conventional Commits, e.g. `feat(languages): add update endpoint`, `chore(flyway): add countries migration`.
