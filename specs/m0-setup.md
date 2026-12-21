# M0: Setup

Goal: a clean repo and a working local toolchain on Windows. No business code.

## Tasks

1. Check tools: `java -version` (21), `git --version`, `mvn -v` (or use the Maven wrapper, Spring Initializr gives one), IntelliJ IDEA Community.
2. Work on drive D:, for example `D:\projects\review-alert`.
3. In the existing GitHub repo (`business-review-alert-automation`), add folders `docs/`, `specs/`, `reference/`, root `CLAUDE.md`, `README.md`.
4. Move the n8n workflow JSON and SerpApi sample outputs into `reference/`. Remove any real API keys from them first.
5. Add `.gitignore` (at least `.env`, `target/`, `.idea/`) and `.env.example` with the variable names from spec.md and empty values.
6. Branch for the work: `m0-setup`. Commit each task separately.

## Done when

- [ ] `java -version` shows 21
- [ ] Repo has docs/, specs/, reference/, CLAUDE.md, README.md
- [ ] `git grep -i "api_key\|bot[0-9]\+:"` finds no real secret
- [ ] `.env` is ignored by git (`git status` does not list it)
- [ ] CLAUDE.md "Commands" section updated if anything is known
- [ ] Merged to `main` with a merge commit after Rani says so
