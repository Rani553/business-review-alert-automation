# M12: Razorpay payments

Goal: an owner can pay for the paid plan with Razorpay; the plan turns on only after the payment is verified on the server. Test mode keys only until go-live.

Start only after M11 is merged and decision 33 (price) is settled by Rani. Branch `m12-razorpay` from `main`.

## Tasks

1. Flyway `V6__payments.sql`: table `payments` (`id`, `owner_id`, `razorpay_order_id`, `razorpay_payment_id` unique null until paid, `amount_paise`, `status` of `CREATED`, `PAID` or `FAILED`, `created_at`).
2. Config: `app.billing.paid-amount-paise` (default 19900), `app.billing.paid-duration-days` (default 365). The server decides the amount; the client never sends one.
3. `POST /api/billing/orders` (logged in): creates a Razorpay order through the Orders API (HTTP Basic with key id and secret, currency INR, `receipt` is our payment id), stores a `CREATED` payment, returns `orderId`, `amount`, `currency` and the public `keyId` for Checkout.
4. `POST /api/billing/verify` (logged in): body has `razorpay_order_id`, `razorpay_payment_id`, `razorpay_signature`. Compute HMAC SHA256 of `orderId|paymentId` with the key secret, compare in constant time. If valid and the order belongs to the caller, mark `PAID` and extend the plan. Invalid signature returns 400 and changes nothing.
5. `POST /api/billing/webhook` (no login): read the **raw body** as a string, verify the `X-Razorpay-Signature` header as HMAC SHA256 of the raw body with `RAZORPAY_WEBHOOK_SECRET`. For events `payment.captured` or `order.paid`, activate the plan. Bad signature returns 400.
6. Activation is idempotent: the same payment id never extends the plan twice, whether it arrives by verify, by webhook, or by both. The paid amount must equal the expected amount.
7. Extending: if the owner is already paid, add the duration after the current expiry; otherwise from now. Set `plan` to `PAID`.
8. Never log the key secret, the webhook secret or full payment payloads.
9. Environment variables: `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`. Use test mode keys.

## Tests (fake Razorpay HTTP, real PostgreSQL)

- Order creation stores a payment and returns the key id but never the secret.
- Verify with a correct signature activates the plan; with a wrong one returns 400.
- Verify for another owner's order is rejected.
- Webhook with a correct signature activates; with a wrong one returns 400.
- Same payment through verify and then webhook extends only once.
- Amount mismatch is rejected.
- Extension adds time after the current expiry for an already paid owner.
- Webhook endpoint needs no token; all other billing endpoints need one.

## Done when

- [ ] All tests pass
- [ ] **Test mode run:** with Razorpay test keys, Rani pays once with a test card through `verify` and `/api/me` shows the paid plan with the right expiry
- [ ] The webhook is tested locally only with computed signatures; the real webhook URL is set in M15
- [ ] Report which items pass and which do not

## Not in M12

Frontend checkout page (M13), invoices, refunds, subscriptions that renew by themselves.
