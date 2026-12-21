# M1: Spring Boot project connected to Supabase

Goal: a Spring Boot app in `backend/` that connects to the existing Supabase database and prints the rows of `businesses` at startup. No SerpApi, Groq or Telegram yet.

## Tasks

1. Generate the project at start.spring.io: Maven, Java 17, Group `com.reviewalert`, Artifact `review-alert`, dependencies Spring Web, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation.
2. Put it in `backend/`.
3. Configure the datasource from `DB_URL`, `DB_USER`, `DB_PASSWORD` (Supabase Session pooler JDBC string). No password in any committed file.
4. Flyway baseline migration `V1__baseline.sql` that matches the existing `businesses` and `reviews` tables, including the unique constraint. With `baseline-on-migrate`, it must not fail on the existing database.
5. JPA entities `Business` and `Review`, and repositories.
6. A startup runner that logs each active business (id and name only).
7. One test: repository loads a business (use Testcontainers or an H2-free approach agreed in the plan; if unsure, ask).

## Done when

- [ ] App starts with the env vars set and logs the two existing businesses (Mashi Biryani World, Tunday Kababi)
- [ ] App fails with a clear message when `DB_PASSWORD` is missing
- [ ] Flyway reports the baseline applied and the schema is unchanged
- [ ] No secret in git history of this branch
- [ ] Tests pass
- [ ] Report which items pass and which do not

## Not in M1

SerpApi client, filter logic, Groq, Telegram, scheduler. Those are M2 to M5.
