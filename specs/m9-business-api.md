# M9: Business and review API

Goal: a logged-in owner can find their business on Google Maps, add it, pause it, and read its reviews. Owners only ever see their own data.

Start only after M8 is merged. Branch `m9-business-api` from `main`.

## Tasks

1. `PlaceSearchProvider` interface with `SerpApiPlaceSearchProvider`: SerpApi `engine=google_maps`, `type=search`, `q=<text>`; returns up to 5 results with `placeId` (from `local_results[].place_id`), `title`, `address`, `rating`, `reviewsCount`. Errors throw a clear exception, mapped to 502.
2. `GET /api/places/search?q=`: needs login, `q` is 3 to 100 characters, limited to 10 searches per owner per hour (429 after that, in memory).
3. `POST /api/businesses` (`placeId`, `businessName`): creates a business with status `active`, `owner_id` of the caller, no Telegram chat yet. The same `placeId` twice for one owner returns 409.
4. `GET /api/businesses` (own list) and `GET /api/businesses/{id}`.
5. `PATCH /api/businesses/{id}` with `status` of `active` or `paused`. `DELETE /api/businesses/{id}` is a soft delete (status `deleted`; reviews stay; the scheduler only checks `active`).
6. `GET /api/businesses/{id}/reviews?page=&size=`: newest first by `reviewed_at` (nulls last), then `created_at`; size at most 50. Each item: reviewer name, rating, text, sentiment, severity, suggested reply, `alerted`, `reviewedAt`.
7. Another owner's business returns 404, not 403. Responses have `telegramConnected` (boolean) and never `telegram_chat_id`.
8. Input validation with clear 400 messages. Business name 1 to 150 characters, trimmed.

## Tests

- Place search with a fake provider: shape of the result, limit of 5, rate limit reached on the 11th call, 502 when the provider fails.
- Create, list, get, pause, resume, delete.
- Owner A cannot read, patch, delete or list reviews of owner B's business (404).
- Duplicate place id returns 409.
- Review pagination and order.
- No response contains `telegram_chat_id`.
- All endpoints return 401 without a token.

## Done when

- [ ] All tests pass
- [ ] With the real app and a real login, Rani searches her own restaurant or any place, adds it, and sees it in the list
- [ ] Report which items pass and which do not

## Not in M9

Telegram linking, plan limits, frontend.
