# M7: Hourly scheduler

Goal: every hour, check all active businesses. One failing business never stops the others. This is the first milestone that can run with real keys.

Start only after M6 is merged. Branch `m7-scheduler` from `main`.

## Tasks

1. `ReviewCheckJob` with `@Scheduled(cron = "${app.scheduler.cron:0 0 * * * *}")` and a switch `app.scheduler.enabled` (default true; false in tests).
2. One cycle: load businesses with status `active`; for each one call `BusinessCheckService.check` inside its own try and catch; wait `app.scheduler.pause-between-businesses` (default 2 s) between businesses; collect results.
3. If a cycle is still running when the next one starts, skip the new one and log it (no overlapping runs).
4. At the end log one summary line: businesses checked, alerts sent, skipped, failed. No review text.
5. Run-once mode: `--app.run-once=true` runs a single cycle at startup and then exits. This is how Rani tests with real keys without waiting for the hour.
6. Required environment variables are checked at startup when the job is enabled: `SERPAPI_KEY`, `GROQ_API_KEY`, `TELEGRAM_BOT_TOKEN`. A missing one stops the app with a message naming the variable.
7. Only one instance of the app may run (no distributed locking yet). Write this in `README.md`.

## Tests (fakes, no network)

- Three businesses, the second throws: the first and third are still checked; summary shows 1 failed.
- A paused business is not checked.
- Overlap guard: a second trigger during a running cycle is skipped.
- Pause between businesses is applied (use a configurable tiny value in the test).
- Run-once mode runs exactly one cycle.
- Startup fails with a clear message when a required variable is missing and the job is enabled.

## Done when

- [ ] All tests pass
- [ ] **Real run:** Rani clears old test rows first (`delete from reviews where business_id = 14;` in the Supabase SQL Editor; business 14 is Mashi Biryani World and must have a `telegram_chat_id`). Then `run-once` sends exactly one Telegram message (aniket thakur, 1 star) and `reviews` has 5 rows for business 14
- [ ] **Real run, second time:** `run-once` sends no message and adds no rows
- [ ] No key, token, chat id or review text in the logs
- [ ] Report which items pass and which do not

## Not in M7

Plans, per-business intervals, API, Telegram onboarding.
