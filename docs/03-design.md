# 03 Design (frontend)

Used by M13. The backend API is in `specs/spec.md`. If this file and the API disagree, stop and ask.

## Who uses it

A small business owner (restaurant, clinic, salon) on a phone, in a hurry, not technical. They want: "tell me when someone writes a bad review, and tell me what to reply." Mobile first; the desktop layout is the same content in a wider column.

## Principles

1. Three taps from login to "I know what happened". The latest negative reviews are the first thing on the dashboard.
2. Plain words. No words like "JWT", "place id", "API".
3. Every screen has a loading state, an empty state and an error state with a next step.
4. Never show a Telegram chat id, token, or key anywhere.

## Visual style

- Tailwind CSS. Light theme only for now.
- Colors: background `slate-50`, text `slate-900`, secondary text `slate-600`, accent `indigo-600` (buttons, links), negative review `red-600` on `red-50`, neutral review `amber-600` on `amber-50`, positive review `green-600` on `green-50`, borders `slate-200`.
- Font: system font stack. Base size 16 px. Buttons at least 44 px high.
- One primary button per screen. Cards with a small radius and a thin border, no heavy shadows.
- Contrast must pass WCAG AA. Never use color alone: sentiment also has a text label.

## Layout

- Top bar: product name on the left, plan badge ("Free" or "Paid") and a menu (Plan, Log out) on the right.
- Content max width 720 px, centered. On phones, full width with 16 px side padding.

## Screens

### 1. Sign up and log in
- Fields: email, password (min 8 characters, a show or hide toggle). One screen with two tabs.
- Errors under the field in plain words ("Email already in use", "Invalid email or password").
- No social login in the MVP.

### 2. Dashboard
- Heading "Your businesses" and the usage text, for example "1 of 1 businesses used".
- One card per business: name, address, status chip (Active, Paused), Telegram chip (Connected, Not connected), count of alerts in the last 30 days, and a "Open" button.
- "Add business" button. If the plan limit is reached it still shows, and tapping it shows the upgrade message.
- Empty state: "Add your first business to get alerts when a customer leaves a bad review."

### 3. Add business (3 steps on one page)
1. Search: one box ("Business name and city"), a Search button, up to 5 result cards (name, address, rating, number of reviews). Hint under the box: "Search the way customers find you on Google Maps."
2. Confirm: the picked place with a "Add this business" button and a "Pick another" link.
3. Connect Telegram: shown right after creation. Steps in words: "Tap the button, press Start in Telegram, come back here." A big "Open Telegram" button (the deep link), a small "Link expires in 24 hours" note, and a "Skip for now" link. A banner on the business says "No alerts until Telegram is connected".

### 4. Business detail
- Header: business name, status chip, Telegram chip, a menu with Pause or Resume, Disconnect Telegram, Delete (delete asks for confirmation).
- "Connect Telegram" card when not connected.
- Reviews list, newest first, paged ("Load more"):
  - Card: stars (visual and "1 of 5" text), sentiment label, reviewer name, date, review text (or "No text" in gray), an "Alert sent" badge when alerted.
  - For negative reviews a "Suggested reply" block with a "Copy" button. The button text changes to "Copied" for 2 seconds.
- Empty state: "No reviews saved yet. The first check runs soon after you connect Telegram."

### 5. Plan
- Current plan, expiry date, and what it includes (number of businesses, how often reviews are checked).
- Upgrade button opens the Razorpay window. After a successful payment: a success message with the new expiry date. After a failure: "Payment did not go through. You were not charged." with a retry button.

### 6. Landing page (only if decision 35 says so)
Decided in the M13 plan after reading the existing `index.html`. One headline, a sample of the Telegram alert (see below), three short benefits, a "Start free" button.

## Alert preview component

A small card that looks like the Telegram message, used on the landing page and in step 3 of Add business, so owners know what they will receive:

```
New negative review: <business name>
Rating: 1/5 by <reviewer>

"<review text>"

Suggested reply:
<reply>
```

## Copy tone

Short, friendly, no jargon, no exclamation marks in errors. English only for now.

## Accessibility

Keyboard reachable, visible focus ring, labels on every input, error text linked to its field, buttons have text (icons are never the only label).

## Not in the design for now

Dark mode, Hindi UI, charts, team members, notification settings, email alerts.
