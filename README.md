# Review Alert

Telegram alerts for new negative Google reviews, with a suggested reply. Spring Boot rebuild of an n8n prototype.

Docs: see `docs/` and `specs/`. Start with `CLAUDE.md`.

## Running

The commands are in `CLAUDE.md`, section Commands. Three things to know:

- **Only one instance of the app may run at a time.** There is no distributed lock yet. Two instances would both run the hourly job, check the same businesses at the same time, and could send the same alert twice.
- **Keep the hourly job off on your own machine.** Put `APP_SCHEDULER_ENABLED=false` in your `.env` (it is in `.env.example`). Every hourly cycle spends real SerpApi searches and can send real Telegram messages. Set it to `true` only on the deployed server.
- **Run-once mode** (`--app.run-once=true`) runs a single check cycle with the real keys and then exits. Use it to test without waiting for the hour. It checks every active business, so pause the ones you do not want to test.

When the job is on, and in run-once mode, `SERPAPI_KEY`, `GROQ_API_KEY` and `TELEGRAM_BOT_TOKEN` must be set. The app stops at startup with a message naming the missing ones.
