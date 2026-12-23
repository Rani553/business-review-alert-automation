# M15: Deploy and go-live

Goal: the app runs on the internet, always on, and a real business owner can use it safely.

Start only after M14 is merged and decision 34 (host) is settled by Rani. Branch `m15-deploy` from `main`.

## Tasks

1. In the plan, compare 2 or 3 hosting options for the backend with monthly cost. The scheduler needs a process that stays running; a free host that sleeps will miss checks. Rani picks one (decision 34).
2. Deploy the backend and the frontend. All variables are set in the host's settings page, never in git. `CORS_ORIGIN` is the real frontend URL.
3. Telegram: switch from long polling to a webhook at `POST /telegram/webhook/{secret}` (random path secret from `TELEGRAM_WEBHOOK_SECRET`); set it with `setWebhook`; polling stays available for local use.
4. Razorpay: add the real webhook URL in the Razorpay dashboard. Move to live keys only after one full test-mode payment works on the deployed app, and only when Rani says so.
5. Admin alert: if SerpApi, Groq or Telegram fails 3 cycles in a row, send one message to `ADMIN_TELEGRAM_CHAT_ID` (Rani), at most once per 6 hours.
6. Pages for real users: Privacy Policy and Terms (plain text drafted for Rani to review; not legal advice).
7. Backups: write down how the Supabase database is backed up and how to restore, in `docs/runbook.md`. Include how to rotate each key.
8. HTTPS only. Rate limit on login and signup stays on.

## Done when

- [ ] The deployed app passes the same manual run as M13 (signup, add business, connect Telegram, reviews, test payment)
- [ ] The scheduler runs two hours in a row without a gap (check the logs)
- [ ] Webhook for Telegram and Razorpay both work on the deployed URL
- [ ] `docs/runbook.md` exists and has the key rotation steps
- [ ] No secret in git, in the image, or in the logs
- [ ] Report which items pass and which do not
