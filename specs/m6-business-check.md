# M6: Check one business end to end

Goal: one service call that checks a single business: fetch reviews, filter, send alerts, save to the database. External services are faked in tests. This milestone also adds the first real Flyway migration.

Start only after M5 is merged. Branch `m6-business-check` from `main`.

## Tasks

1. Flyway `V2__schema_fixes.sql` (first migration that really runs on Supabase; Rani must approve the SQL in the plan):
   - add `reviews.reviewed_at timestamptz null`
   - `alter table businesses alter column telegram_chat_id drop not null`
   - `drop index if exists reviews_review_id_idx` (the global unique index on review_id alone; uniqueness stays on `(business_id, review_id)`)
   Update the entities.
2. `BusinessCheckService.check(Business)` returns `CheckResult` (`status`, `fetched`, `alerted`, `baselineSaved`). Statuses: `DONE`, `SKIPPED_NO_CHAT`, `NO_REVIEWS`.
3. Flow:
   1. If the business has no `telegram_chat_id`, return `SKIPPED_NO_CHAT`. Nothing is fetched or saved (decision 23).
   2. `ReviewProvider.fetchNewestReviews(placeId)`. If it throws, the exception goes up to the caller. If the list is empty, return `NO_REVIEWS`.
   3. Load saved review ids for the business. Run `ReviewFilter` with the business `createdAt` as signup time.
   4. For each review in `toAlert` (newest first): `ReplySuggester.analyze` (a fallback is fine), then `AlertSender.send`, then save the review with `alerted=true`. If send throws, stop the alert loop, do not save that review, and remember that the run had a failure.
   5. Save `toBaseline` with `alerted=false` **only if no alert failed in step 4** (decision 22).
4. Saving a review: reviewer name, text, rating, sentiment from stars, severity score, suggested reply (null if fallback), `alerted`, `review_id`, `business_id`, `reviewed_at` from the review's date. Use `INSERT ... ON CONFLICT (business_id, review_id) DO NOTHING` with that explicit conflict target. Never a bare `ON CONFLICT DO NOTHING`, so any other constraint failure raises an error instead of being swallowed.
5. If the database save fails after Telegram succeeded, retry the save once, then log an error (without review text) and continue. A duplicate alert on the next run is accepted (decision 24).
6. Log one line per check: business id, counts, status. No review text, no chat id.
7. After a failed alert the method throws `AlertDeliveryException` (after finishing what could be saved), so the scheduler can count it as a failed business.

## Tests (fakes for provider, suggester, sender; real PostgreSQL via Testcontainers)

- Mashi first run: 1 message sent (aniket thakur), 5 rows saved, only that row has `alerted=true`.
- Tunday first run: 1 message (rajeev ranjan misra, 3 stars, empty text).
- Second run with the same data: no Groq call, no Telegram call, no new rows.
- First run, Telegram fails: 0 rows saved, exception thrown; next run (Telegram works) alerts the same review.
- Repeat run, two new negatives, the second send fails: the first is saved as alerted, the second is not saved, baseline is not saved, and the next run retries only the second.
- Groq fails: the alert is still sent with the fallback text and the saved severity is from stars.
- Business without chat id: `SKIPPED_NO_CHAT`, provider never called.
- Provider throws: exception propagates, nothing saved.
- Empty provider list: `NO_REVIEWS`.
- The same `review_id` saved for two different businesses works (both rows exist).
- A business with a null `telegram_chat_id` can be saved and returns `SKIPPED_NO_CHAT`.

## Done when

- [ ] All tests pass on a throwaway PostgreSQL
- [ ] V2 migration applied to Supabase only after Rani approved it; existing rows are unharmed
- [ ] No review text, chat id, key or token in logs
- [ ] Report which items pass and which do not

## Not in M6

Scheduler, looping over businesses, plans, API.
