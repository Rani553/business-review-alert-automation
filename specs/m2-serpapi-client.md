# M2: SerpApi review provider

Goal: given a Google place id, return the newest reviews as clean Java objects. Everything is tested on the sample responses in `reference/`; no real API call in the normal test run.

Start only after M1 is merged. Branch `m2-serpapi-client` from `main`.

## Tasks

1. Domain record `ReviewData` (package `review`): `reviewId`, `reviewerName`, `reviewText`, `starRating` (int), `isoDate` (`Instant`).
2. Interface `ReviewProvider` (package `provider`): `List<ReviewData> fetchNewestReviews(String placeId)`. The rest of the app depends only on this interface.
3. `SerpApiReviewProvider` implements it with Spring `RestClient`.
   - Request: `engine=google_maps_reviews`, `place_id`, `sort_by=newestFirst`, `hl=en`, `api_key` from `SERPAPI_KEY`. Base URL and timeout (default 20 s) are configurable.
   - Mapping from the JSON `reviews[]`: `review_id` to `reviewId`, `user.name` to `reviewerName` (default `Anonymous`), `snippet` to `reviewText` (default empty string), `rating` to `starRating`, `iso_date` to `isoDate`.
   - Skip a review that has no `review_id`, `rating` or `iso_date`, and log a warning without the review text.
   - Only the first page is read. No pagination in the MVP.
4. Errors: HTTP error, timeout, invalid JSON, or a JSON body with an `error` field all throw `ReviewProviderException` with a short message. A valid response with no `reviews` is an empty list, not an error. An `error` body that says there are no results (case-insensitive match on "hasn't returned any results" or "no results") is also an empty list (decision 40); every other `error` body throws. (The caller in M7 catches the exception per business.)
5. Logging: never log the `api_key`. If a URL is logged, remove that parameter first.
6. A configuration properties class for the above, bound from environment variables. `SERPAPI_KEY` is only required when the provider is used.
7. Copy the two sample files from `reference/` into `backend/src/test/resources/` for tests (keep `reference/` itself unchanged).

## Tests (MockRestServiceServer or similar, no network)

- Mashi Biryani sample: 5 reviews; the first is Shakti Singh Karmacharya, 5 stars, `2026-09-13T14:26:38Z`; the second is aniket thakur, 1 star.
- Tunday Kababi sample: 8 reviews; the first is rajeev ranjan misra, 3 stars, empty text (stays an empty string).
- A review without `user.name` becomes `Anonymous`.
- A review without `review_id` is skipped.
- Response `{"error": "..."}` throws `ReviewProviderException`.
- HTTP 500 and a timeout throw `ReviewProviderException`.
- Empty `reviews` returns an empty list.
- The request sent contains `sort_by=newestFirst` and `place_id`.
- Optional live test, disabled unless `RUN_LIVE_TESTS=true`: fetch one real place and assert at least one review. It must never run by default.

## Done when

- [ ] All tests above pass without network and without `SERPAPI_KEY`
- [ ] The live test is skipped by default
- [ ] No key in code, tests, resources or logs
- [ ] Nothing outside `provider`, `review` (the record only) and config is changed
- [ ] Report which items pass and which do not

## Not in M2

Filtering, database writes, Groq, Telegram, scheduler, pagination.
