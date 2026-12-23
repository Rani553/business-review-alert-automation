# M3: Review filter (the core rules)

Goal: pure Java logic that decides which fetched reviews alert and which are saved as baseline. This is the heart of the product, so it is tested heavily. No network, no Spring context needed for the filter tests.

Start only after M2 is merged. Branch `m3-review-filter` from `main`.

## Tasks

1. `Sentiment.fromStars(int)`: 4 and 5 `POSITIVE`, 3 `NEUTRAL`, 1 and 2 `NEGATIVE`.
2. `FilterResult` record: `toAlert` (list of `ReviewData`), `toBaseline` (list of `ReviewData`), `firstRun` (boolean).
3. `ReviewFilter.apply(List<ReviewData> fetched, Set<String> savedReviewIds, Instant businessSignupTime)` returns a `FilterResult`. No clock, no database, no logging of review text.
4. A `ReviewRepository` method that returns all saved `review_id` values for one business (no limit), with a repository test on a throwaway PostgreSQL (same approach as M1).

## Rules (these are the contract)

- Duplicates inside `fetched` (same `reviewId`) are treated as one review (first occurrence).
- First run means `savedReviewIds` is empty.
  - `toAlert`: the single newest review with `starRating <= 3`, newest by `isoDate`; on a tie, the first one in fetched order. If there is no negative review, `toAlert` is empty.
  - `toBaseline`: every other fetched review.
- Repeat run (`savedReviewIds` not empty).
  - A review is new if its `reviewId` is not in `savedReviewIds`. Already saved reviews appear in neither list.
  - `toAlert`: new reviews with `starRating <= 3` and `isoDate >= businessSignupTime`.
  - `toBaseline`: the remaining new reviews.
- Rating 3 counts as negative for alerts. Rating 3 has sentiment `NEUTRAL`; the two facts do not conflict.
- `toAlert` is sorted newest first.
- Empty `fetched` gives empty lists.

## Tests (write them first)

Use values from the `reference/` samples where possible.

1. Mashi first run, nothing saved: `toAlert` is exactly aniket thakur (1 star, 2026-09-08); `toBaseline` has the other 4, including ALOK DWIVEDI (1 star, older).
2. Tunday first run: `toAlert` is rajeev ranjan misra (3 stars, empty text).
3. First run with only positive reviews: `toAlert` empty, all reviews in `toBaseline`.
4. Repeat run, every fetched id already saved: both lists empty.
5. Repeat run, one new 1-star review dated after signup plus old backlog reviews (not yet saved) dated before signup: only the new one alerts; the backlog goes to `toBaseline`.
6. Repeat run, new 5-star review after signup: no alert, goes to `toBaseline`.
7. Repeat run, review dated exactly at signup time: alerts (the comparison is `>=`).
8. Two new negative reviews after signup: both alert, newest first.
9. Duplicate `reviewId` in fetched: handled once.
10. Empty fetched list.
11. Sentiment mapping for 1 to 5.

## Done when

- [ ] All 11 tests pass
- [ ] `ReviewFilter` has no dependency on Spring, the database or the clock
- [ ] Repository test passes
- [ ] The rules above match `specs/spec.md`; if they ever differ, stop and ask
- [ ] Report which items pass and which do not

## Not in M3

Saving reviews, Groq, Telegram, scheduler.
