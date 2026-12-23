# M10: Telegram deep-link onboarding

Goal: an owner connects their own Telegram chat to a business by tapping a link. No one has to type a chat id.

Start only after M9 is merged. Branch `m10-telegram-onboarding` from `main`.

## Tasks

1. Flyway `V4__telegram_link_tokens.sql`: table `telegram_link_tokens` (`id`, `business_id`, `token_hash` unique, `created_at`, `expires_at`, `used_at`).
2. `POST /api/businesses/{id}/telegram-link` (own business only): creates a random token (24 random bytes, URL-safe base64), stores only its SHA-256 hash, expires in 24 hours, replaces any older unused token for that business. Returns `deepLink` = `https://t.me/<TELEGRAM_BOT_USERNAME>?start=<token>` and `expiresAt`. The raw token is shown only here.
3. `TelegramUpdateSource` interface and a long-polling implementation: calls `getUpdates` with an offset, handles only private chats, switchable with `app.telegram.polling.enabled`. At startup call `deleteWebhook` so polling works. Only one app instance may poll.
4. Update handler:
   - `/start <token>` with a valid, unused, unexpired token: set the business `telegram_chat_id`, mark the token used, reply "Connected to <business name>. You will get alerts for new negative reviews here."
   - Invalid, expired or used token: reply "This link is invalid or has expired. Open a new one from your dashboard."
   - `/start` without a token or any other text: reply with a short help text.
   - Groups and channels are ignored.
5. After a successful link, run `BusinessCheckService.check` once for that business in the background, so the owner gets the first alert (newest negative review) right away. A failure there is only logged.
6. `DELETE /api/businesses/{id}/telegram` unlinks (sets chat id to null).
7. Never log the raw token, chat ids with message text, or the bot token.
8. `TELEGRAM_BOT_USERNAME` is read from the environment.

## Tests (fake update source, real PostgreSQL)

- Valid token links the chat and marks the token used; the same token a second time is rejected.
- Expired token, unknown token, and a token of another business are rejected.
- A new link request invalidates the older token.
- Group chat messages are ignored.
- After linking, the immediate check is triggered once (fake service).
- Unlink sets the chat id to null.
- Another owner cannot create a link for my business (404).
- Only the token hash is stored.

## Done when

- [ ] All tests pass
- [ ] **Real run:** Rani adds a business through the API, requests the link, opens it in Telegram, taps Start, gets the "Connected" reply, and receives the first alert if that business has a negative review in the latest fetch
- [ ] No token, chat id or message text in logs
- [ ] Report which items pass and which do not

## Not in M10

Webhook mode (after deploy), plan limits, frontend.
