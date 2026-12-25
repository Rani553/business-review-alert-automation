# Review Alert

Telegram alerts for new negative Google reviews, with a suggested reply. Spring Boot rebuild of an n8n prototype.

Docs: see `docs/` and `specs/`. Start with `CLAUDE.md`.

## Running

The commands are in `CLAUDE.md`, section Commands. Three things to know:

- **Only one instance of the app may run at a time.** There is no distributed lock yet. Two instances would both run the hourly job, check the same businesses at the same time, and could send the same alert twice.
- **Keep the hourly job off on your own machine.** Put `APP_SCHEDULER_ENABLED=false` in your `.env` (it is in `.env.example`). Every hourly cycle spends real SerpApi searches and can send real Telegram messages. Set it to `true` only on the deployed server.
- **Run-once mode** (`--app.run-once=true`) runs a single check cycle with the real keys and then exits. Use it to test without waiting for the hour. It checks every active business, so pause the ones you do not want to test.

When the job is on, and in run-once mode, `SERPAPI_KEY`, `GROQ_API_KEY` and `TELEGRAM_BOT_TOKEN` must be set. The app stops at startup with a message naming the missing ones.

## Owner API (M8)

A normal run starts the web server on port 8080. It needs `JWT_SECRET` in `.env` (at least 32 bytes, see `.env.example`); run-once mode starts without a web server and does not need it.

- `POST /api/auth/signup` and `POST /api/auth/login` (email and password) return a token that is valid for 24 hours. `GET /api/me` with `Authorization: Bearer <token>` returns the owner. Everything else under `/api` needs a token, and everything outside `/api` is denied.
- A password is 8 to 72 bytes. It is stored only as a BCrypt hash, and no password, hash or token is ever logged or returned.
- Five failed logins for the same email and address within 15 minutes block that email and address for the rest of the window (HTTP 429). The counters are in memory: they reset when the app restarts, and they are per instance, which is one more reason to run a single instance. Behind a proxy every request would look like it comes from the proxy, so this needs a look at M15.
