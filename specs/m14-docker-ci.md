# M14: Docker and CI

Goal: anyone can run the whole app with one command, and every pull request is tested automatically.

Start only after M13 is merged. Branch `m14-docker-ci` from `main`.

## Tasks

1. `backend/Dockerfile`: multi-stage build (Maven build, then a slim Java 21 runtime image), non-root user, port 8080, no secrets baked in.
2. `frontend/Dockerfile`: build the app, serve the static files with a small web server image.
3. `docker-compose.yml` in the repo root: backend and frontend, config from a `.env` file. The database stays on Supabase (no local database container for the app). Include a health check.
4. Add Spring Boot Actuator with only `/actuator/health` exposed.
5. `.github/workflows/ci.yml`, on pull requests and pushes to `main`: backend tests (Docker is available on the runner for Testcontainers), frontend tests and build. No secrets are needed for CI; tests use fakes and throwaway databases.
6. `.dockerignore` files so `.env`, `target/` and `node_modules/` never enter an image.
7. Update `README.md`: how to run with Docker, how to run tests, the list of environment variables (names only).

## Done when

- [ ] `docker compose up --build` starts both services and `/actuator/health` returns UP
- [ ] `docker history` and the image files contain no secret
- [ ] CI is green on a pull request, and red when a test is broken on purpose (check once, then revert)
- [ ] README commands work from a fresh clone
- [ ] Report which items pass and which do not

## Not in M14

Deployment (M15).
