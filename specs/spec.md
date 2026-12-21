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

`business`, `review`, `provider` (SerpApi), `ai` (Groq), `alert` (Telegram), `scheduler`, `config`.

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
- Groq: chat completion, JSON answer with sentiment, severity, suggested reply. Strip code fences before parsing. Parse failure gives a fallback.
- Telegram: `sendMessage` to the business `telegram_chat_id`. Review text and reply cut to 1500 characters.

## Config (environment variables)

`DB_URL`, `DB_USER`, `DB_PASSWORD`, `SERPAPI_KEY`, `GROQ_API_KEY`, `GROQ_MODEL`, `TELEGRAM_BOT_TOKEN`.

## Test data

`reference/` holds SerpApi sample outputs for Mashi Biryani World and Tunday Kababi. Expected for the Mashi sample on first run: exactly one alert ("aniket thakur", 1 star) and four baseline rows.
