# LFAE.Api

REST API for the Life For All Europe website and its dashboard. Spring Boot 4.1, Java 25, PostgreSQL 18.
The front end is the sibling repository [LFAE.Client](../LFAE.Client).

## Run it locally

You need Docker, Java 25 and, to sign in to the dashboard, the client running too.

1. **Settings.** Copy [.env.example](.env.example) to `.env` and fill it in. It is git-ignored: never
   commit it. Ask Isaac for the Google client id and secret.
2. **Database.** `docker compose up -d` starts PostgreSQL on `localhost:5432` with two databases:
   `lfae` (the API's) and `lfae_test` (the tests'). On a Docker volume created before 2026-12-10,
   `lfae_test` doesn't exist yet. Create it once:

   ```bash
   docker exec lfae-db psql -U lfae_admin -d lfae -c "CREATE DATABASE lfae_test OWNER lfae_admin"
   ```

3. **API.** `./mvnw spring-boot:run` starts it on http://localhost:8080. Flyway creates the tables
   on the first start. On a database with no owner yet, `LFAE_BOOTSTRAP_OWNER_EMAIL` becomes the first owner.
4. **Client.** In LFAE.Client, `pnpm start` serves it on http://localhost:4200 and forwards
   `/api/**` to the API.
5. **Sign in.** Open http://localhost:4200/api/oauth2/authorization/google and choose the Google
   account of `LFAE_BOOTSTRAP_OWNER_EMAIL`. You end up on `localhost:4200/dashboard`, signed in.
   Use `4200`, not `8080`: the session cookie and Google's return address belong to the client's address.

### Example churches

A new database has no churches. [scripts/seed-churches.sql](scripts/seed-churches.sql) adds the 15 of
today's website, without photos or contacts. Start the API once first (Flyway creates the tables), then:

```bash
docker cp scripts/seed-churches.sql lfae-db:/
docker exec lfae-db psql -U lfae_admin -d lfae -v ON_ERROR_STOP=1 -f seed-churches.sql
```

It ends with `INSERT 0 15`. It never changes a church that is already there, so it can be run again.

## Tests

`./mvnw test` runs them all against `lfae_test`, never `lfae`. The database must be running.

## More

- [CLAUDE.md](CLAUDE.md): architecture and conventions.
- The developer docs (`LFAE.Docs`, "How sign-in works" and "Sign-in: technical guide") explain
  sign-in, sessions and roles case by case.
