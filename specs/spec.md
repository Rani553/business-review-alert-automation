# Spec: how it is built

## Architecture (MVP)

One Spring Boot app, one scheduled job.

```
Scheduler (every hour)
  -> BusinessRepository: active businesses
  -> for each business (errors caught per business):
       ReviewProvider (SerpApi) -> list of Review
       ReviewFilter (pure logic) -> toAlert (0 or 1+), toBaseline
       for each toAlert:
          ReplySuggester (Groq) -> suggested reply (fallback text if it fails)
          AlertSender (Telegram) -> send
          ReviewRepository -> save alerted=true
       ReviewRepository -> save toBaseline alerted=false (ignore duplicates)
```

## Packages (base `com.reviewalert`)

`business`, `review`, `provider` (SerpApi), `ai` (Groq), `alert` (Telegram), `scheduler`, `config`, and later `auth` (M8), `place` (M9), `telegram` (M10) and `util`.

## Data (existing tables)

businesses: id, business_name, maps_url (holds Google place_id), telegram_chat_id, email, status, created_at

reviews: id, business_id, review_id, reviewer_name, review_text, star_rating, sentiment, severity_score, suggested_reply, alerted, created_at. Unique (business_id, review_id).

## Filter rules (ReviewFilter)

Input: fetched reviews, set of already-saved review ids for the business, business signup time.

- No saved ids (first run): toAlert = newest review with rating <= 3 (at most one). toBaseline = every other fetched review.
- Saved ids exist (repeat run): new = fetched reviews whose id is not saved. toAlert = new with rating <= 3 and iso_date >= signup time. toBaseline = remaining new reviews.
- Signup `created_at` from the database is treated as UTC.

## External calls

- SerpApi: `engine=google_maps_reviews`, `place_id`, `sort_by=newestFirst`, `hl=en`. Wait 2 s between businesses.
- Groq: chat completion, JSON answer with severity and suggested reply (sentiment comes from the stars). Strip code fences before parsing. Parse failure gives a fallback.
- Telegram: `sendMessage` to the business `telegram_chat_id`. Review text and reply cut to 1500 characters.

## Config (environment variables)

`DB_URL`, `DB_USER`, `DB_PASSWORD`, `SERPAPI_KEY`, `GROQ_API_KEY`, `GROQ_MODEL`, `TELEGRAM_BOT_TOKEN`.

## Test data

`reference/` holds SerpApi sample outputs for Mashi Biryani World and Tunday Kababi. Expected for the Mashi sample on first run: exactly one alert ("aniket thakur", 1 star) and four baseline rows.

## Appendix: data model and config added after M5

Flyway migrations (V1 is the baseline of the existing tables):

- V2 (M6): `V2__schema_fixes.sql`: add `reviews.reviewed_at timestamptz null`; drop NOT NULL on `businesses.telegram_chat_id`; drop index `reviews_review_id_idx`
- V3 (M8): table `owners` (id, email unique lowercase, password_hash, created_at); `businesses.owner_id` references owners, nullable
- V4 (M9): `V4__owner_place_unique.sql`: unique index `businesses_owner_place_unique` on `businesses (owner_id, maps_url)` where `owner_id is not null and status is distinct from 'deleted'`
- V5 (M10): `V5__telegram_link_tokens.sql`: table `telegram_link_tokens` (id, business_id references businesses on delete cascade, token_hash unique and 64 lowercase hex characters, created_at, expires_at, used_at), at most one open (unused) link per business by a partial unique index, RLS on with no policies
- V6 (M11): `owners.plan` ('FREE' or 'PAID', default 'FREE'), `owners.plan_expires_at timestamptz null`, `businesses.last_checked_at timestamptz null`
- V7 (M12): table `payments` (id, owner_id, razorpay_order_id, razorpay_payment_id unique, amount_paise, status, created_at)

V3, V4 and V5 (like every applied migration) are never edited: Flyway checks each applied file against its checksum, so even a changed comment stops the app from starting. A change goes into a new migration.

Environment variables, added by milestone:

- M4: `GROQ_API_KEY`, `GROQ_MODEL`
- M5: `TELEGRAM_BOT_TOKEN`
- M7: `SERPAPI_KEY`
- M8: `JWT_SECRET`
- M10: `TELEGRAM_BOT_USERNAME` (the bot name without @, for the connect link), `TELEGRAM_POLLING_ENABLED` (default false; true only on the one deployed server), `TELEGRAM_FIRST_CHECK_ENABLED` (default true)
- M9: no new variable; the place search limit is the setting `app.place-search.max-per-hour` (default 10 per owner per hour)
- M10: `TELEGRAM_BOT_USERNAME`
- M12: `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`
- M13: `CORS_ORIGIN` (backend), `VITE_API_URL` (frontend)

API (all under `/api`, JWT required except signup, login and the Razorpay webhook):

- `POST /auth/signup`, `POST /auth/login`, `GET /me`
- `GET /places/search?q=`
- `POST /businesses`, `GET /businesses`, `GET /businesses/{id}`, `PATCH /businesses/{id}`, `DELETE /businesses/{id}`
- `GET /businesses/{id}/reviews`
- `POST /businesses/{id}/telegram-link`, `DELETE /businesses/{id}/telegram`
- `POST /billing/orders`, `POST /billing/verify`, `POST /billing/webhook`

Rules that apply to every endpoint: an owner can only see or change their own businesses (others return 404); responses never contain `telegram_chat_id`, password hashes, tokens (except the login JWT) or keys.

### Business and review API (M9)

All need a token. Every error is `{status, message}` (a 400 for a field adds `fields` with our own message, never the submitted value).

- `GET /places/search?q=`: `q` trimmed, 3 to 100 characters. Answer: up to 5 of `{placeId, title, address, rating, reviewsCount}`. 400 for a bad `q`, 429 with `Retry-After` after 10 searches in an hour (per owner), 502 `Place search is unavailable` when SerpApi fails.
- `POST /businesses` `{placeId, businessName}`: 201 with a business. 409 `You already added this place`.
- `GET /businesses`: the owner's active and paused businesses, newest first. `GET /businesses/{id}`.
- A business is `{id, businessName, placeId, status, telegramConnected, createdAt}`. Never the chat id.
- `PATCH /businesses/{id}` `{status: "active" | "paused"}`: 200 with the business. `DELETE /businesses/{id}`: 204, soft delete.
- `GET /businesses/{id}/reviews?page=&size=`: page from 0, size 1 to 50 (default 20). Answer `{items, page, size, totalElements, totalPages}`; an item is `{reviewerName, rating, text, sentiment, severity, suggestedReply, alerted, reviewedAt}`; newest review date first, reviews without a date last, then save time.
- Another owner's business, a missing one, a deleted one and one without an owner all answer `404 {"status":404,"message":"Business not found"}`, the same bytes in every case.

### Telegram linking (M10)

- `POST /businesses/{id}/telegram-link` (own business): 201 `{deepLink, expiresAt}`, `Cache-Control: no-store`. The link is shown only in this answer. `deepLink` is `https://t.me/<bot>?start=<token>`; the token is 24 random bytes, URL-safe base64 (32 characters), only its SHA-256 hash is stored, it works once and for 24 hours, and a new link replaces an older unused one. 404 `Business not found` for another owner's, missing, deleted or unowned business. 503 `Telegram linking is not available` when `TELEGRAM_BOT_USERNAME` is not set (nothing is stored).
- `DELETE /businesses/{id}/telegram`: 204, clears the chat id and drops the open link; 204 also when nothing was connected; the same 404 as above.
- No API ever returns a chat id or a token (after the one answer above).
- The bot (long polling, `app.telegram.polling.enabled`): `/start <token>` in a private chat connects the chat and answers `Connected to <business name>. You will get alerts for new negative reviews here.`; an unknown, used, expired or deleted-business token answers `This link is invalid or has expired. Open a new one from your dashboard.`; `/start` alone or other text answers a short help text; groups, channels and anything that is not text are ignored.
- After a link, one check of that business runs in the background (only if it is active, at most once per 10 minutes per business, never at the same time as another check of it). A failure is only logged.
