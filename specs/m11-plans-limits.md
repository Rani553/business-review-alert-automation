# M11: Free and paid plans

Goal: each owner has a plan; the plan decides how many businesses they can add and how often they are checked. Limits live in config only.

Start only after M10 is merged and decision 31 (the limits) is settled by Rani. Branch `m11-plans-limits` from `main`.

## Tasks

1. Flyway `V5__plans.sql`: `owners.plan` (`FREE` or `PAID`, default `FREE`), `owners.plan_expires_at timestamptz null`, `businesses.last_checked_at timestamptz null`.
2. `PlanLimits` configuration class with defaults (changeable without code):
   - FREE: `max-businesses=1`, `check-interval-hours=24`
   - PAID: `max-businesses=5`, `check-interval-hours=1`
3. `PlanService.effectivePlan(owner)`: `PAID` when `plan` is `PAID` and `plan_expires_at` is in the future, otherwise `FREE`. An owner with no row (businesses whose `owner_id` is null) counts as `PAID` (decision 32).
4. `POST /api/businesses` returns 403 with code `PLAN_LIMIT` and a clear message when the owner already has the maximum number of non-deleted businesses.
5. Scheduler: the job still runs every hour, but checks a business only when `last_checked_at` is null or older than the owner's interval. Set `last_checked_at` after a check that reached the provider successfully; a provider failure does not set it, so the next hour retries.
6. If an owner falls back to FREE with more businesses than allowed, only the oldest allowed ones (by `created_at`) are checked; the rest are kept and not deleted.
7. `GET /api/me` also returns plan, expiry, limits and current usage.

## Tests

- Effective plan with a future expiry, a past expiry, and null expiry.
- A free owner cannot add a second business (403 `PLAN_LIMIT`); a paid owner can add up to 5.
- Scheduler skips a free business checked 3 hours ago, and checks one checked 25 hours ago.
- Provider failure leaves `last_checked_at` unchanged.
- After downgrade, only the oldest business is checked.
- Legacy business with null owner behaves as paid.
- Changing the config values changes the behaviour without code changes.

## Done when

- [ ] All tests pass
- [ ] The two prototype businesses still get checked hourly
- [ ] Report which items pass and which do not

## Not in M11

Payments, frontend.
