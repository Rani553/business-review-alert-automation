# M8: Owner signup and login with JWT

Goal: business owners can sign up and log in. Every later endpoint needs a valid token.

Start only after M7 is merged. Branch `m8-owner-auth` from `main`.

## Tasks

1. Add dependencies: Spring Security, and a JWT library (use the one Spring Security's OAuth2 resource server provides or `jjwt`; show the choice in the plan).
2. Flyway `V3__owners.sql`: table `owners` (`id`, `email` unique and stored lowercase, `password_hash`, `created_at`); `businesses.owner_id` references `owners`, nullable. Entities and repositories.
3. `POST /api/auth/signup` (`email`, `password`): email must be valid, password at least 8 characters, email normalised to lowercase. A duplicate email returns 409. Passwords are hashed with BCrypt. Returns the token.
4. `POST /api/auth/login`: any failure returns 401 with the same message "Invalid email or password" (no hint which part was wrong). Returns the token.
5. `GET /api/me`: returns `id` and `email` of the logged-in owner.
6. JWT: HS256, subject is the owner id, expiry 24 hours (decision 30). The secret comes from `JWT_SECRET` and must be at least 32 bytes; the app refuses to start without it.
7. Security config: stateless, CSRF off (bearer tokens only), `/api/auth/**` open, everything under `/api/**` needs a token, 401 with a JSON body when missing or invalid. Do not open anything else by accident (the scheduler endpoints, if any, stay closed).
8. A simple login attempt limit: 5 failed logins per email and IP in 15 minutes returns 429 (in-memory is fine; note that it resets on restart).
9. Never log passwords, hashes or tokens.

## Tests (MockMvc, real PostgreSQL via Testcontainers)

- Signup then login works; token opens `/api/me`.
- Duplicate email (also with different letter case) returns 409.
- Short password and bad email return 400.
- Wrong password and unknown email return the same 401 body.
- No token, malformed token, tampered token and expired token return 401.
- The sixth failed login in the window returns 429.
- The password hash is never in any response.

## Done when

- [ ] All tests pass
- [ ] App refuses to start without `JWT_SECRET` or with a short one
- [ ] Rani signs up once through the API, and her two prototype businesses get `owner_id` set by a SQL she runs (Claude Code writes the SQL and does not run it)
- [ ] Report which items pass and which do not

## Not in M8

Business endpoints, plans, frontend, refresh tokens, password reset, email verification.
