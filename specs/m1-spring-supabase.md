# M1: Spring Boot project connected to Supabase

Goal: a Spring Boot app in `backend/` that connects to the existing Supabase database, loads `businesses` and `reviews` through JPA, and logs the active businesses at startup. No SerpApi, Groq or Telegram yet.

## Before you start (Rani does this once)

Create `.env` in the repo root (it is git-ignored) with:

```
DB_URL=jdbc:postgresql://<session-pooler-host>:5432/postgres?sslmode=require
DB_USER=postgres.izsosefbaeywgyagheam
DB_PASSWORD=<database password>
```

The host comes from the Supabase dashboard: Connect, Session pooler. If `.env` is missing, stop and ask. Never ask Rani to paste the password into chat.

## Tasks

1. Generate the project at start.spring.io: Maven, Java 21, Group `com.reviewalert`, Artifact `review-alert`. Dependencies: Spring Web, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation. Put it in `backend/`.
2. `application.yml`: datasource from `DB_URL`, `DB_USER`, `DB_PASSWORD`. Load the root `.env` with `spring.config.import=optional:file:...[.properties]`. No default for the password, so the app stops with a clear message when it is missing. `spring.jpa.hibernate.ddl-auto=validate`.
3. Read the real schema: query `information_schema.columns` for `businesses` and `reviews` through the app's own connection (or `psql` if installed). Show the result to Rani before writing the migration.
4. Flyway `V1__baseline.sql` that matches the real schema exactly, including the unique constraint `(business_id, review_id)`. Use `baseline-on-migrate=true` and `baseline-version=1`, so Supabase treats V1 as already applied and is not touched, while an empty database (tests) gets V1 run.
5. Entities `Business` and `Review`, and Spring Data repositories.
   - Column `businesses.maps_url` holds the Google place id. Keep the column name; name the Java field `placeId`.
   - `businesses.created_at` has no timezone. Treat it as UTC and expose it as `Instant`.
6. A startup runner that logs the `id` and `businessName` of each active business, nothing else.
7. Tests: a repository test against a real PostgreSQL. Use Testcontainers if Docker is available (check `docker --version` in the plan and ask Rani if it is missing). Do not point tests at the Supabase database.
8. Fill the "Commands" section of `CLAUDE.md` (run app, run tests).

## Done when

- [ ] App starts with `.env` set and logs the two existing businesses (Mashi Biryani World, Tunday Kababi)
- [ ] App stops with a clear message when `DB_PASSWORD` is missing
- [ ] Flyway reports baseline on the Supabase database; `businesses` and `reviews` are not changed, and the only new object is `flyway_schema_history` (Rani enables RLS on it after the first run)
- [ ] `ddl-auto=validate` passes, so entities match the tables
- [ ] Tests pass on a throwaway PostgreSQL, not on Supabase
- [ ] `git grep` finds no password, key or JDBC string with credentials in the branch
- [ ] `CLAUDE.md` Commands section is filled
- [ ] Report which items pass and which do not

## Not in M1

SerpApi client, filter logic, Groq, Telegram, scheduler.
