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
