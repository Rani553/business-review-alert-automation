# Decisions

Status: DECIDED, ASSUMED (Claude assumed it, Rani must confirm), OPEN.

| # | Decision | Status | Why |
|---|----------|--------|-----|
| 1 | Rebuild in Spring Boot, no n8n in the final product | DECIDED | Product features (auth, plans, payments, onboarding) and tests are easier in code. n8n files stay in `reference/` as spec and test data. |
| 2 | Database stays Supabase PostgreSQL; tables `businesses` and `reviews` already exist | DECIDED | Already created and tested. Flyway takes over from M1 (baseline migration matches the existing schema). |
| 3 | Unique constraint `(business_id, review_id)` on `reviews` | DECIDED | Database-level guarantee a review is stored once. |
| 4 | Order: send Telegram first, then save as alerted | DECIDED | Saving first would lose the alert if Telegram fails. |
| 5 | First run alerts only the newest negative review; the rest saved as baseline | DECIDED | Avoids flooding a new customer with old reviews. |
| 6 | Later runs: new + rating <= 3 + dated on or after signup | DECIDED | Stops old backlog reviews from alerting as "new". |
| 7 | Sentiment from stars: 4-5 Positive, 3 Neutral, 1-2 Negative | DECIDED | Matches prototype. |
| 8 | LLM: Groq `openai/gpt-oss-120b` | DECIDED | `llama-3.3-70b-versatile` returned 404. Model name goes in config, not code. |
| 9 | Review source: SerpApi `google_maps_reviews`, `sort_by=newestFirst` | DECIDED | Works today. Hidden behind a `ReviewProvider` interface. |
| 10 | Java 21 LTS (installed: Temurin 21.0.12), Maven, Spring Boot (current stable) | DECIDED | Matches the installed JDK and the women-safety project. |
| 11 | Project lives at D:\dev\projects\review-alert on Windows | DECIDED | C: has little free space. |
| 17 | Supabase RLS enabled on businesses and reviews (21 Dec 2026), no policies. The anon key that sits in old commits of index.html can read nothing. Backend uses the DB password connection | DECIDED | Repo is public; anon key was committed. |
| 12 | Provider cost: hourly polling is about 720 searches per business per month | OPEN | Options: higher price, slower free-plan polling, later switch to Google Business Profile API. |
| 13 | Per-business Telegram chat id via deep link | OPEN | Prototype used one chat id for testing. |
| 14 | Free vs paid limits | OPEN | Decide before M-plans milestone. |
| 15 | Deploy target (Render, Railway, VPS) | OPEN | Decide before deployment milestone. |
| 16 | Existing HTML file's role (landing page vs dashboard prototype) | OPEN | Waiting for Rani to share its code. |
| 18 | Only the first page of SerpApi reviews is read; no pagination in the MVP | ASSUMED | Newest reviews are enough for hourly checks. One search per business per run. |
| 19 | Saved review ids are loaded without a limit (the n8n prototype used the newest 200) | ASSUMED | Correctness first; revisit if a business has thousands of reviews. |
| 20 | The dashboard needs the date of the review itself, not only the time we saved it | DECIDED (see 25) | Solved by the `reviewed_at` column added in Flyway V2 (M6). |
| 21 | Java field `placeId` maps to column `maps_url` | DECIDED | Column holds the Google place id; renaming it is not worth a migration now. |
| 22 | Alert order: Telegram first, then save as alerted. Baseline reviews are saved only if every alert of that run succeeded | DECIDED | If a first-run alert fails but baseline is saved, the old negative review would never alert again (it is older than signup time). |
| 23 | A business without `telegram_chat_id` is skipped entirely: nothing is fetched or saved | DECIDED | Otherwise the first-run alert is lost before the owner connects Telegram. |
| 24 | Delivery is at-least-once: if Telegram succeeds but the database save fails, a duplicate alert is possible next run | ASSUMED | Rare; the opposite order loses alerts. |
| 25 | A nullable `reviewed_at timestamptz` column is added to `reviews` in Flyway V2 (M6) and filled from the review's iso date | DECIDED | Needed for the dashboard; resolves row 20. |
| 26 | If Groq fails, the alert is still sent, with severity from stars (1 gives 9, 2 gives 7, 3 gives 5) and a note that no suggestion could be generated | ASSUMED | An alert without a suggestion is better than no alert. |
| 27 | Telegram updates are read by long polling until the app is deployed; webhook after M15 | ASSUMED | Polling works on a laptop without a public URL. |
| 28 | Telegram link tokens are random, stored as SHA-256 hash, expire in 24 hours, single use | DECIDED | A leaked database row must not leak a working link. |
| 29 | Adding a business uses a SerpApi Google Maps search so the owner picks the place; limited per owner per hour | ASSUMED | Owners do not know place ids. Protects the SerpApi quota. |
| 30 | JWT HS256, 24 hour access token, no refresh token in the MVP | ASSUMED | Keep auth small first. |
| 31 | Free plan: 1 business, checked every 24 hours. Paid plan: 5 businesses, checked every hour. Values live in config | OPEN | Depends on SerpApi cost per search. Decide before M11. |
| 32 | Businesses with `owner_id` null (the two prototype businesses) are treated as paid | ASSUMED | So the test businesses keep working after plans arrive. |
| 33 | Paid price 199 rupees per year, set in config | OPEN | Hourly checks cost about 720 searches per business per month. Decide before M12. |
| 34 | Deployment host | OPEN | The scheduler needs an always-on process; a host that sleeps will miss checks. Decide at the M15 plan. |
| 35 | What the existing `index.html` becomes (landing page, dashboard base, or dropped) | OPEN | Decide at the M13 plan after Claude Code reads it. It must never call Supabase directly. |
| 36 | Flyway creates `flyway_schema_history` on Supabase; RLS is enabled on it by Rani after the first run | DECIDED | Baseline needs the table; the spec line was reworded accordingly. |
| 37 | `businesses.telegram_chat_id` is NOT NULL in the real database; V2 (M6) drops NOT NULL | DECIDED | M9 creates businesses without a chat id; M10 sets it later. |
| 38 | The unique index `reviews_review_id_idx` on `review_id` alone is kept in V1 (it matches the real database) and dropped in V2 (M6) | DECIDED | Uniqueness belongs on (business_id, review_id). A global unique index would make the same Google review fail to save for a second business, and with a bare ON CONFLICT DO NOTHING it would be dropped silently and alerts would repeat every hour. |
| 39 | SerpApi provider (M2): a review whose `rating` or `iso_date` is present but cannot be parsed is skipped like a missing one; a blank place id throws `ReviewProviderException` | ASSUMED | The spec only says "missing". A bad review or business must not stop the run for the others (rule 3); M7 catches the exception per business. |
| 40 | SerpApi "no results" error body is treated as an empty review list (new business with no reviews yet) | ASSUMED | The exact error text for google_maps_reviews is not verified. All other error bodies still throw. Verify when a real zero-review place is available. |
| 41 | Review filter (M3): `Sentiment.fromStars` throws `IllegalArgumentException` for a rating outside 1 to 5, but `ReviewFilter` never calls it (it compares `rating <= 3`, so 0 counts as negative and 6 does not). `toBaseline` keeps fetched order, and alerts with the same date keep fetched order | ASSUMED | The spec is silent on these. An odd rating from the API must never stop a business check (rule 3). |
| 42 | The sentiment column keeps the spelling Positive / Neutral / Negative; code uses the enum and `Sentiment.label()` when saving | DECIDED | Matches the existing rows and decision 7. |
| 43 | Groq suggester (M4): (1) the fallback never throws for a rating outside 1 to 5: 1 or less gives 9, 4 or more gives 1; (2) a blank `suggested_reply` counts as missing, so it is a fallback; (3) `severity_score` counts only when it is a JSON number (a decimal is cut to a whole number, then clamped to 1 to 10), a string such as "8" or any other type is invalid and gives a fallback; (4) review text is cut at 1500 Java characters without splitting an emoji, and the same for the 600 character reply cut | ASSUMED | The spec is silent on these. A bad Groq answer or an odd rating must never stop a business check (rule 3). Sentiment is not asked from Groq; it comes from the stars (decisions 7 and 42). |
| 44 | Telegram sender (M5): (1) a review or reply cut at 1500 characters keeps those 1500 and then gets `…`, so at most 1501, and the cut never splits an emoji; (2) business name and reviewer name are each cut to 100 characters with `…`, so the whole text stays under the Telegram limit of 4096 (otherwise Telegram rejects it and the same review would fail every hour); (3) a blank reviewer name becomes `Unknown reviewer`, a blank suggested reply is treated as no reply, a null business name becomes an empty string; (4) `AlertDeliveryException` is unchecked, like `ReviewProviderException`; (5) the sender does not retry: a 429 or 5xx throws and the next hourly run retries. Telegram's error `description` is logged as Telegram sends it (with the token replaced and cut to 200 characters). The duplicate of `TextCut` in `alert/` is merged into one shared helper in M6. | ASSUMED | The spec is silent on these. A bad chat or a Telegram outage must never stop the run for other businesses (rule 3), and a failed delivery must leave the review unalerted (rule in CLAUDE.md). |
