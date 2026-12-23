# M5: Telegram alert sender

Goal: send one alert message to one Telegram chat. If Telegram does not accept it, throw, so the caller knows the review was not delivered.

Start only after M4 is merged. Branch `m5-telegram-sender` from `main`.

## Tasks

1. Record `AlertMessage` (package `alert`): `businessName`, `reviewerName`, `starRating`, `reviewText`, `suggestedReply` (nullable).
2. Interface `AlertSender`: `void send(String chatId, AlertMessage message)`; throws `AlertDeliveryException`.
3. `AlertTextFormatter`: builds the plain text (no parse mode, so no escaping bugs):
   ```
   New negative review: <businessName>
   Rating: <n>/5 by <reviewerName>

   "<review text, or (no text) when empty>"

   Suggested reply:
   <reply, or "No suggestion could be generated this time." when null>
   ```
   Review text and reply are each cut to 1500 characters. Add an ellipsis when cut.
4. `TelegramAlertSender` with Spring `RestClient`: POST `https://api.telegram.org/bot<TOKEN>/sendMessage` with JSON `chat_id` and `text`. Success only when the HTTP status is 200 and the body has `"ok": true`. Anything else (`ok:false`, HTTP 4xx or 5xx, timeout, blank chat id) throws `AlertDeliveryException`. Timeout 15 s.
5. The token is part of the URL. It must never appear in logs, exception messages or stack traces. Log only the chat id and the Telegram error description.
6. `TELEGRAM_BOT_TOKEN` is read from the environment and is only required when the sender is used.

## Tests (no network)

- Formatter: normal message; empty review text; null reply; 3000 character text is cut; a reviewer name with special characters stays intact.
- `ok:true` response sends without exception.
- `ok:false` with "chat not found", HTTP 403 (bot blocked by user), HTTP 500 and timeout all throw `AlertDeliveryException`.
- Blank chat id throws before any request is made.
- The exception message and captured logs do not contain the token.
- Optional live test, disabled unless `RUN_LIVE_TESTS=true`, sending to a chat id from the environment.

## Done when

- [ ] All tests pass without network and without the token
- [ ] The token never appears in logs or exceptions
- [ ] Only the `alert` package and config changed
- [ ] Report which items pass and which do not

## Not in M5

Saving, Groq, scheduler, linking chats to businesses.
