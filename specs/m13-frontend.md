# M13: React frontend

Goal: a web dashboard where an owner signs up, adds a business, connects Telegram, reads reviews, and upgrades the plan. The frontend talks only to our backend API, never to Supabase or SerpApi directly.

Start only after M12 is merged. Branch `m13-frontend` from `main`.

## Tasks

1. Create `frontend/` with Vite, React, TypeScript and Tailwind CSS. API base URL from `VITE_API_URL`.
2. Read the existing `index.html` in the repo root first. In the plan, tell Rani what it contains and propose one of: reuse it as the landing page, use it only as a design reference, or remove it (decision 35). Do not copy any key from it. It must not call Supabase directly.
3. Pages:
   - Sign up and log in.
   - Dashboard: list of businesses with status, Telegram connected or not, plan usage (for example "1 of 1 businesses").
   - Add business: search box that calls `/api/places/search`, shows up to 5 results (name, address, rating), the owner picks one, then it is created.
   - Business detail: pause or resume, delete, "Connect Telegram" button (shows the deep link and a button that opens it; "Disconnect" when connected), and the reviews list with rating, sentiment, text, suggested reply and an alerted badge, paged.
   - Plan page: current plan and expiry, an Upgrade button that opens Razorpay Checkout (script from `https://checkout.razorpay.com/v1/checkout.js`) with the order from `/api/billing/orders`, then calls `/api/billing/verify`.
4. The token is kept in `localStorage` (decision to confirm in the plan, with the XSS tradeoff written down). A 401 anywhere sends the user to login.
5. Clear loading, empty and error states on every page. Plan limit error `PLAN_LIMIT` shows a message with an Upgrade link.
6. Backend: add CORS for the origin in `CORS_ORIGIN` only (no wildcard).
7. English text only for now. No secrets in the frontend; the Razorpay key id comes from the order response.

## Tests (Vitest and React Testing Library, API mocked)

- Login success stores the token and opens the dashboard; wrong password shows the error.
- Add business flow: search, pick, created, appears in the list.
- `PLAN_LIMIT` error shows the upgrade message.
- Reviews list renders rating, sentiment and the alerted badge, and pages.
- A 401 response redirects to login.
- Connect Telegram shows the deep link.

## Done when

- [ ] Tests pass and `npm run build` succeeds
- [ ] **Manual run:** with backend and frontend running locally, Rani signs up, adds a business, connects Telegram, sees reviews, and pays in test mode
- [ ] No key or token committed
- [ ] Report which items pass and which do not

## Not in M13

Hindi UI, password reset, admin pages, payment invoices.
