# CLAUDE.md: Review Alert (working name)

Owner: Rani. Working name: Review Alert (not final).

A Spring Boot service that checks Google reviews of registered businesses every hour and sends the owner a Telegram alert, with a suggested reply, when a new negative review (3 stars or less) appears. It replaces the n8n prototype. Free and paid plans come later.

## Source of truth

Read these before any work. If they disagree with this file, the docs win. If the docs disagree with each other, stop and ask.

1. `docs/02-prd.md`: what to build
2. `docs/decisions.md`: what is decided and what is still open
3. `specs/spec.md`: how to build it (architecture, data, rules)
4. `specs/mN-*.md`: the spec for the milestone being worked on
5. `docs/01-problem-solution.md`: background
6. `reference/`: the n8n prototype (workflow JSON, SerpApi sample outputs). Use it as test data and behaviour reference. Do not copy its secrets.

## How we work: Plan, Spec, Generate, Validate

1. **Plan.** For each milestone, read its spec and show a short plan first. Write no code until Rani approves the plan.
2. **Spec.** The milestone spec is the contract. If something is missing or unclear, ask. Do not invent requirements. If you must assume something, list it and add it to `docs/decisions.md` as ASSUMED.
3. **Generate.** Work on a branch named after the milestone (`m1-spring-supabase`). Build only what the milestone lists.
4. **Validate.** Run the tests and check every "Done when" item. Report which pass and which do not. Do not say done until they pass.
5. Commit in small steps, one task per commit, clear messages. Author is Rani only: no Co-Authored-By line. Merge with merge commits, not squash. Do not merge to `main` until Rani says so.

One milestone at a time. Do not start the next one.

## Stack

- Java 21 LTS, Spring Boot, Maven
- PostgreSQL on Supabase, Spring Data JPA, Flyway
- Later: Spring Security + JWT, React + TypeScript, Razorpay, Docker, GitHub Actions
- Use current stable versions from Spring Initializr. Do not pin old versions.

## Repo layout

```
CLAUDE.md
README.md
docs/        product documents (do not edit without being asked)
specs/       technical specs
reference/   n8n prototype files and sample data (read-only)
backend/     Spring Boot app
.env.example
```

## Commands

Keep this current. Commands are for PowerShell. Needs Java 21 and a `.env` file in the repo root with `DB_URL`, `DB_USER`, `DB_PASSWORD` (see `.env.example`).

**Local runs must keep Telegram polling off too (`TELEGRAM_POLLING_ENABLED=false`, the default) except while you test the linking with a dev bot, see below.**

**Local runs must keep the hourly job off: put `APP_SCHEDULER_ENABLED=false` in your `.env`** (it is in `.env.example`). Every hourly cycle spends real SerpApi searches and can send real Telegram messages. Set it to `true` only on the deployed server. Only one instance of the app may run at a time.

The app loads the root `.env` from its working directory: `./.env` when started from the repo root, `../.env` when started from `backend/`. Either works. The app stops with a clear message naming every missing setting (never a value). `DB_URL`, `DB_USER` and `DB_PASSWORD` are always required. `SERPAPI_KEY`, `GROQ_API_KEY` and `TELEGRAM_BOT_TOKEN` are also required when the hourly job is on (`APP_SCHEDULER_ENABLED` not `false`) and in run-once mode. `JWT_SECRET` (at least 32 bytes) is required whenever the web server starts, which is every normal run but **not** run-once mode, which starts without a web server. Make one with the PowerShell line in `.env.example` and never paste it anywhere.

- Run app, from `backend/`: `.\mvnw.cmd spring-boot:run`
- Run app, from the repo root: build once with `cd backend; .\mvnw.cmd package -DskipTests; cd ..`, then `java -jar backend\target\review-alert-0.0.1-SNAPSHOT.jar`
- Run app, from IntelliJ: open `ReviewAlertApplication` and run it (or create a Spring Boot run configuration for it). Set Working directory to `$MODULE_WORKING_DIR$` (the `backend` folder, the default) or to the repo root. Leave the environment variables empty: the password stays in `.env`, never in the run configuration.
- Run once (one real check cycle with real keys, then the app exits; exit code 0, or 1 when a business failed). It checks every active business, so set the ones you do not want to test to `paused` first. Needs all six settings in `.env`. From `backend/`:
  ```powershell
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--app.run-once=true"
  ```
  From IntelliJ: put `--app.run-once=true` in Program arguments of the run configuration. The log shows one `Business check:` line per business and one `Review check cycle finished:` line. Real end-to-end test of Mashi Biryani World (business 14, with Business 15 paused), in the Supabase SQL Editor first:
  ```sql
  select id, business_name, telegram_chat_id, status from businesses where id in (14, 15);
  update businesses set status = 'paused' where id = 15;
  delete from reviews where business_id = 14;
  ```
  Run once. Pass: exactly one Telegram message, the number of rows for business 14 equals `fetched` in the log, and exactly one row has `alerted = true`. Run once again: `alerted=0 baselineSaved=0`, no message, no new rows. Afterwards `update businesses set status = 'active' where id = 15;`.
- Try the owner API by hand (signup, login, `/api/me`). Start the app as above with `APP_SCHEDULER_ENABLED=false` and `JWT_SECRET` in `.env` (log shows `Hourly job is OFF` and `Tomcat started on port 8080`; no SerpApi, Groq or Telegram call is made), then in a second PowerShell window:
  ```powershell
  $base = "http://localhost:8080"

  # Prints "<status>  <body>" for every answer, error answers included. On Windows PowerShell 5.1 the body of an
  # error answer is read from the response stream, because ErrorDetails.Message can be empty there.
  function Call([string]$Method, [string]$Path, [string]$Json = $null, [string]$Token = $null) {
      $req = @{ Uri = "$base$Path"; Method = $Method; UseBasicParsing = $true; ContentType = "application/json" }
      if ($Json)  { $req.Body = $Json }
      if ($Token) { $req.Headers = @{ Authorization = "Bearer $Token" } }
      try {
          $r = Invoke-WebRequest @req
          $content = $r.Content
          if ($content -is [byte[]]) { $content = [System.Text.Encoding]::UTF8.GetString($content) }
          "{0}  {1}" -f [int]$r.StatusCode, $content
      } catch {
          $resp = $_.Exception.Response
          if ($null -eq $resp) { "no answer  " + $_.Exception.Message; return }
          $body = ""
          $retry = $null
          if ($resp -is [System.Net.HttpWebResponse]) {
              $stream = $resp.GetResponseStream()
              if ($stream.CanSeek) { $stream.Position = 0 }
              $reader = New-Object System.IO.StreamReader($stream)
              $body = $reader.ReadToEnd()
              $reader.Close()
              $retry = $resp.Headers["Retry-After"]
          } else {
              $body = $_.ErrorDetails.Message
              $values = $null
              if ($resp.Headers.TryGetValues("Retry-After", [ref]$values)) { $retry = $values -join "" }
          }
          $suffix = ""
          if ($retry) { $suffix = "   (Retry-After: $retry)" }
          "{0}  {1}{2}" -f [int]$resp.StatusCode, $body, $suffix
      }
  }

  Call POST /api/auth/signup '{"email":"Manual-Test@Example.com","password":"correct-horse-battery"}'   # 201 + token (capitals on purpose)
  $login = Invoke-RestMethod -Method Post -Uri "$base/api/auth/login" -ContentType "application/json" -Body '{"email":"manual-test@example.com","password":"correct-horse-battery"}'
  $token = $login.token
  Call GET /api/me $null $token                                                                            # 200 {"id":N,"email":"manual-test@example.com"}
  Call GET /api/me                                                                                          # 401 Authentication required
  Call POST /api/auth/login '{"email":"manual-test@example.com","password":"wrong-password-1"}'            # 401 Invalid email or password
  Call POST /api/auth/login '{"email":"nobody@example.com","password":"wrong-password-1"}'                 # 401, exactly the same body
  Call POST /api/auth/signup '{"email":"MANUAL-TEST@example.com","password":"correct-horse-battery"}'      # 409
  Call POST /api/auth/signup '{"email":"other@example.com","password":"short"}'                            # 400, names the field, no value
  ```
  The login limit last, because it blocks that email on your address for 15 minutes (restart the app to reset it): `1..6 | ForEach-Object { Call POST /api/auth/login '{"email":"manual-test@example.com","password":"wrong-password-1"}' }` gives 401 five times and then 429. Clean up in the Supabase SQL Editor: `delete from owners where email = 'manual-test@example.com';`
- Try the business API by hand (M9: place search, add, pause, delete, reviews, and a second owner who must never see the first owner's business). It spends **3 real SerpApi searches** (2 for owner A, 1 for owner B). The first start with M9 applies migration V4 (a unique index on `businesses`). Before that start, run this in the Supabase SQL Editor; it must return no rows, or the migration fails and the app does not start:
  ```sql
  select owner_id, maps_url, count(*) from businesses
   where owner_id is not null and status is distinct from 'deleted'
   group by owner_id, maps_url having count(*) > 1;
  ```
  Start the app as for the M8 test (`APP_SCHEDULER_ENABLED=false`, `JWT_SECRET` and `SERPAPI_KEY` in `.env`), with the place search limit lowered to 2 per owner per hour so the limit is easy to see (the normal limit is 10, `app.place-search.max-per-hour`). From `backend/`:
  ```powershell
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--app.place-search.max-per-hour=2"
  ```
  Then run this in a second PowerShell window (it has its own `Call` helper; the comments say what you should see). The lines that start with `SAME as a missing business` are the important ones: owner B gets exactly the same 404 for owner A's business as for a business that does not exist. If one says `DIFFERENT`, stop and tell Claude.
  ```powershell
  $base = "http://localhost:8080"

  # Prints "<status>  <body>" for every answer, error answers included. On Windows PowerShell 5.1 the body of an
  # error answer is read from the response stream, because ErrorDetails.Message can be empty there.
  function Call([string]$Method, [string]$Path, [string]$Json = $null, [string]$Token = $null) {
      $req = @{ Uri = "$base$Path"; Method = $Method; UseBasicParsing = $true; ContentType = "application/json" }
      if ($Json)  { $req.Body = $Json }
      if ($Token) { $req.Headers = @{ Authorization = "Bearer $Token" } }
      try {
          $r = Invoke-WebRequest @req
          $content = $r.Content
          if ($content -is [byte[]]) { $content = [System.Text.Encoding]::UTF8.GetString($content) }
          "{0}  {1}" -f [int]$r.StatusCode, $content
      } catch {
          $resp = $_.Exception.Response
          if ($null -eq $resp) { "no answer  " + $_.Exception.Message; return }
          $body = ""
          $retry = $null
          if ($resp -is [System.Net.HttpWebResponse]) {
              $stream = $resp.GetResponseStream()
              if ($stream.CanSeek) { $stream.Position = 0 }
              $reader = New-Object System.IO.StreamReader($stream)
              $body = $reader.ReadToEnd()
              $reader.Close()
              $retry = $resp.Headers["Retry-After"]
          } else {
              $body = $_.ErrorDetails.Message
              $values = $null
              if ($resp.Headers.TryGetValues("Retry-After", [ref]$values)) { $retry = $values -join "" }
          }
          $suffix = ""
          if ($retry) { $suffix = "   (Retry-After: $retry)" }
          "{0}  {1}{2}" -f [int]$resp.StatusCode, $body, $suffix
      }
  }

  $pw = "correct-horse-battery"
  function Credentials([string]$email) { '{"email":"' + $email + '","password":"' + $pw + '"}' }
  function Login([string]$email) {
      (Invoke-RestMethod -Method Post -Uri "$base/api/auth/login" -ContentType "application/json" -Body (Credentials $email)).token
  }

  # --- two owners ---
  Call POST /api/auth/signup (Credentials "owner-a@example.com")     # 201 + token
  Call POST /api/auth/signup (Credentials "owner-b@example.com")     # 201 + token
  $a = Login "owner-a@example.com"
  $b = Login "owner-b@example.com"

  # --- place search (each good search spends one real SerpApi search; the limit here is 2 per owner per hour) ---
  $places = Invoke-RestMethod -Uri "$base/api/places/search?q=Mashi%20Biryani%20World" -Headers @{ Authorization = "Bearer $a" }
  $places | ConvertTo-Json -Depth 3                                  # up to 5 places: placeId, title, address, rating, reviewsCount
  Call GET "/api/places/search?q=ab" $null $a                        # 400 {"status":400,"message":"Invalid request","fields":{"q":"must be 3 to 100 characters"}}, spends nothing
  Call GET "/api/places/search?q=Mashi" $null $a                     # 200 [...]  (2nd real search of owner A)
  Call GET "/api/places/search?q=Mashi" $null $a                     # 429 Too many place searches, with Retry-After (about 3600), spends nothing
  Call GET "/api/places/search?q=Mashi" $null $b                     # 200 [...]  owner B has their own limit (1 real search)
  Call GET "/api/places/search?q=Mashi"                              # 401 Authentication required

  # --- add, list, get, pause, resume as owner A ---
  $placeId = @($places)[0].placeId
  $body = @{ placeId = $placeId; businessName = "  My Test Place  " } | ConvertTo-Json
  $biz = Invoke-RestMethod -Method Post -Uri "$base/api/businesses" -ContentType "application/json" -Headers @{ Authorization = "Bearer $a" } -Body $body
  $biz | ConvertTo-Json                                              # businessName "My Test Place" (trimmed), status active, telegramConnected false, no chat id anywhere
  $id = $biz.id
  Call POST /api/businesses $body $a                                 # 409 {"status":409,"message":"You already added this place"}
  Call POST /api/businesses '{"placeId":"x","businessName":""}' $a   # 400, fields.businessName "is required", the value is not echoed
  Call GET /api/businesses $null $a                                  # 200, a list with exactly that business
  Call GET "/api/businesses/$id" $null $a                            # 200
  Call GET "/api/businesses/$id/reviews" $null $a                    # 200 {"items":[],"page":0,"size":20,"totalElements":0,"totalPages":0}
  Call GET "/api/businesses/$id/reviews?size=51" $null $a            # 400, fields.size "must be 1 to 50"
  Call PATCH "/api/businesses/$id" '{"status":"paused"}' $a          # 200, status paused
  Call PATCH "/api/businesses/$id" '{"status":"deleted"}' $a         # 400, fields.status "must be active or paused"
  Call PATCH "/api/businesses/$id" '{"status":"active"}' $a          # 200, status active

  # --- owner B against owner A's business: every answer must be the same 404 as for a business that does not exist ---
  $missing = Call GET /api/businesses/999999 $null $b                # 404 {"status":404,"message":"Business not found"}
  $missing
  foreach ($try in @(
          @("GET",    "/api/businesses/$id",         $null),
          @("GET",    "/api/businesses/$id/reviews", $null),
          @("PATCH",  "/api/businesses/$id",         '{"status":"paused"}'),
          @("DELETE", "/api/businesses/$id",         $null))) {
      $answer = Call $try[0] $try[1] $try[2] $b
      $same = Call $try[0] ($try[1] -replace "/$id", "/999999") $try[2] $b
      if ($answer -eq $same) { "SAME as a missing business: " + $try[0] + " " + $try[1] + "   ->   " + $answer }
      else { "DIFFERENT: " + $try[0] + " " + $try[1] + "   ->   " + $answer + "   |   " + $same }
  }
  Call GET /api/businesses $null $b                                  # 200 []
  Call GET "/api/businesses/$id" $null $a                            # 200, still active: B changed nothing

  # --- delete ---
  Call DELETE "/api/businesses/$id" $null $a                         # 204 (empty body)
  Call GET "/api/businesses/$id" $null $a                            # 404 {"status":404,"message":"Business not found"}
  Call GET /api/businesses $null $a                                  # 200 []
  Call GET /api/businesses                                           # 401 Authentication required
  ```
  Clean up in the Supabase SQL Editor (it only touches the two test owners, never businesses 14 and 15):
  ```sql
  delete from businesses where owner_id in (select id from owners where email in ('owner-a@example.com', 'owner-b@example.com'));
  delete from owners where email in ('owner-a@example.com', 'owner-b@example.com');
  ```
  After the SQL that gave your own owner businesses 14 and 15, log in as yourself and run `Call GET /api/businesses $null $token`: both businesses are listed with `telegramConnected: true`, and `Call GET /api/businesses/14/reviews $null $token` shows their reviews.
- Try the Telegram linking by hand (M10) with your **own dev bot** and your own Telegram account. The first check after linking is a real one: it spends 1 SerpApi search and 1 Groq call and can send 1 real alert (put `TELEGRAM_FIRST_CHECK_ENABLED=false` in `.env` to test only the linking). The first start with M10 applies migration V5 (a new table, nothing to check beforehand).

  **Dev bot setup, once:**
  1. In Telegram open `@BotFather`, send `/newbot`, give it a name and a username that ends in `bot` (for example `ReviewAlertDevBot`). BotFather answers with a token. Copy it, and never paste it into a chat, a file in the repo or a commit.
  2. Put these in your root `.env` (the token and name of the DEV bot, no `@` in the name):
     ```
     TELEGRAM_BOT_TOKEN=<token of the dev bot>
     TELEGRAM_BOT_USERNAME=ReviewAlertDevBot
     TELEGRAM_POLLING_ENABLED=true
     APP_SCHEDULER_ENABLED=false
     ```
     `TELEGRAM_BOT_TOKEN` can only hold one bot: while it holds the dev bot, alerts and links go through the dev bot. Keep the production token in a safe place outside the repo (a password manager) and put it back later.
  3. When you are done, set `TELEGRAM_POLLING_ENABLED=false` again.

  **The production bot and the dev bot must never both be polled at the same time.** Telegram allows one poller per bot (a second one gets HTTP 409), and starting the poller deletes any webhook of that bot. And both app instances would share one Supabase database: a link made for one bot could be used on the other, and both would run first checks and alerts for the same businesses. So when a deployed server polls the production bot, switch its polling off (`TELEGRAM_POLLING_ENABLED=false`) before you poll the dev bot on your laptop, and switch it on again afterwards. Never point your laptop at the production bot while polling is on. Only one instance of the app may run at a time, as always.

  Start the app from `backend/` with `.\mvnw.cmd spring-boot:run`. The log must show `Telegram polling is ON`, `Telegram polling started` and `Hourly job is OFF`. Put the place id of business 14 in the script (run `select maps_url from businesses where id = 14;` in the Supabase SQL Editor): the same place can be added by a second owner, and it has a negative review in the latest fetch. Then, in a second PowerShell window:
  ```powershell
  $base = "http://localhost:8080"

  # Prints "<status>  <body>" for every answer, error answers included. On Windows PowerShell 5.1 the body of an
  # error answer is read from the response stream, because ErrorDetails.Message can be empty there.
  function Call([string]$Method, [string]$Path, [string]$Json = $null, [string]$Token = $null) {
      $req = @{ Uri = "$base$Path"; Method = $Method; UseBasicParsing = $true; ContentType = "application/json" }
      if ($Json)  { $req.Body = $Json }
      if ($Token) { $req.Headers = @{ Authorization = "Bearer $Token" } }
      try {
          $r = Invoke-WebRequest @req
          $content = $r.Content
          if ($content -is [byte[]]) { $content = [System.Text.Encoding]::UTF8.GetString($content) }
          "{0}  {1}" -f [int]$r.StatusCode, $content
      } catch {
          $resp = $_.Exception.Response
          if ($null -eq $resp) { "no answer  " + $_.Exception.Message; return }
          $body = ""
          $retry = $null
          if ($resp -is [System.Net.HttpWebResponse]) {
              $stream = $resp.GetResponseStream()
              if ($stream.CanSeek) { $stream.Position = 0 }
              $reader = New-Object System.IO.StreamReader($stream)
              $body = $reader.ReadToEnd()
              $reader.Close()
              $retry = $resp.Headers["Retry-After"]
          } else {
              $body = $_.ErrorDetails.Message
              $values = $null
              if ($resp.Headers.TryGetValues("Retry-After", [ref]$values)) { $retry = $values -join "" }
          }
          $suffix = ""
          if ($retry) { $suffix = "   (Retry-After: $retry)" }
          "{0}  {1}{2}" -f [int]$resp.StatusCode, $body, $suffix
      }
  }

  $pw = "correct-horse-battery"
  function Credentials([string]$email) { '{"email":"' + $email + '","password":"' + $pw + '"}' }
  function Login([string]$email) {
      (Invoke-RestMethod -Method Post -Uri "$base/api/auth/login" -ContentType "application/json" -Body (Credentials $email)).token
  }

  # --- two owners: the one who connects Telegram, and a stranger ---
  Call POST /api/auth/signup (Credentials "owner-m10@example.com")       # 201 + token
  Call POST /api/auth/signup (Credentials "owner-m10-b@example.com")     # 201 + token
  $t = Login "owner-m10@example.com"
  $b = Login "owner-m10-b@example.com"

  # --- a business with a negative review in the latest fetch: paste the place id of business 14 ---
  # In the Supabase SQL Editor: select maps_url from businesses where id = 14;
  $placeId = "PASTE-THE-PLACE-ID-OF-BUSINESS-14-HERE"
  $body = @{ placeId = $placeId; businessName = "M10 Test" } | ConvertTo-Json
  $biz = Invoke-RestMethod -Method Post -Uri "$base/api/businesses" -ContentType "application/json" -Headers @{ Authorization = "Bearer $t" } -Body $body
  $biz | ConvertTo-Json                                              # status active, telegramConnected false
  $id = $biz.id

  # --- the stranger cannot make a link: the same 404 as for a business that does not exist ---
  Call POST "/api/businesses/$id/telegram-link" $null $b             # 404 {"status":404,"message":"Business not found"}
  Call POST "/api/businesses/999999/telegram-link" $null $b          # 404, exactly the same body
  Call POST "/api/businesses/$id/telegram-link"                      # 401 Authentication required

  # --- the owner makes a link. It is shown only now: there is no way to read it again ---
  $link = Invoke-RestMethod -Method Post -Uri "$base/api/businesses/$id/telegram-link" -Headers @{ Authorization = "Bearer $t" }
  $link | ConvertTo-Json                                             # deepLink https://t.me/<your dev bot>?start=<32 characters>, expiresAt about 24 hours from now
  Start-Process $link.deepLink                                       # opens Telegram: tap START in the chat with your dev bot

  # --- now look at Telegram (see the list in CLAUDE.md), then: ---
  Call GET "/api/businesses/$id" $null $t                            # telegramConnected true, and no chat id anywhere
  Call GET "/api/businesses/$id/reviews" $null $t                    # after the first check: the reviews, exactly one with alerted true

  # --- a link works once: open the same link again (Start-Process below) and the bot says it is invalid or expired ---
  Start-Process $link.deepLink

  # --- a new link replaces an older unused one ---
  $first = Invoke-RestMethod -Method Post -Uri "$base/api/businesses/$id/telegram-link" -Headers @{ Authorization = "Bearer $t" }
  $second = Invoke-RestMethod -Method Post -Uri "$base/api/businesses/$id/telegram-link" -Headers @{ Authorization = "Bearer $t" }
  Start-Process $first.deepLink                                      # the bot answers: invalid or expired (the older link is dead)
  # Start-Process $second.deepLink                                   # this one would connect again (it needs no new first check within 10 minutes)

  # --- disconnect ---
  Call DELETE "/api/businesses/$id/telegram" $null $b                # 404, the same body as above (the stranger cannot unlink)
  Call DELETE "/api/businesses/$id/telegram" $null $t                # 204 (empty body)
  Call GET "/api/businesses/$id" $null $t                            # telegramConnected false
  Call DELETE "/api/businesses/$id/telegram" $null $t                # 204 again: nothing to disconnect is fine
  ```
  **What you should see in Telegram** (in the chat with your dev bot):
  - After you tap Start on the first link: `Connected to M10 Test. You will get alerts for new negative reviews here.`
  - Within about a minute, one alert for the newest negative review (with a severity and a suggested reply). Nothing else is sent, however many reviews were fetched.
  - The same link opened again, and the older of two links: `This link is invalid or has expired. Open a new one from your dashboard.`
  - `/start` without a link, or any other text such as `hello`: `Hi! I send you alerts about new negative Google reviews of your business. To connect a business, open its connect link from your dashboard and tap Start here.`
  - A message to the bot from a group (add the bot to a test group and send `/start <a valid link token>`): no answer, and the business stays unconnected.
  - Stop the app, send `hello` to the bot, start the app again: one help answer, and no repeated `Connected` or `invalid` answers for the old messages.

  **What you should see in the log:** `Telegram link: LINKED businessId=N` (and `INVALID` or `HELP` lines), `Business check: ...` lines of the first check. Never a token, a chat id, message text, a business name or the bot token.

  **What you should see in the Supabase SQL Editor**, after the first link and the first check (replace the id by the one the script printed):
  ```sql
  select id, business_name, telegram_chat_id is not null as connected, status from businesses where business_name = 'M10 Test';
  select id, business_id, left(token_hash, 8) as hash_start, length(token_hash) as hash_length, created_at, expires_at, used_at from telegram_link_tokens where business_id = <id> order by id desc;
  select count(*) as saved, count(*) filter (where alerted) as alerted from reviews where business_id = <id>;
  ```
  The first shows `connected = true`. The second shows a used link with `hash_length = 64` and a `used_at` (and the raw token nowhere). The third shows `saved` equal to `fetched` in the log and exactly one `alerted`.

  **Clean up, in this order, only for the two test owners (it never touches businesses 14 and 15):**
  ```sql
  -- 0) look first: this must list only the test businesses, never id 14 or 15
  select id, business_name, owner_id from businesses where owner_id in (select id from owners where email in ('owner-m10@example.com', 'owner-m10-b@example.com'));
  -- 1) the reviews of the test businesses (reviews has no cascade, so they must go first)
  delete from reviews where business_id in (select id from businesses where id not in (14, 15) and owner_id in (select id from owners where email in ('owner-m10@example.com', 'owner-m10-b@example.com')));
  -- 2) the link tokens, if there are any left (they would also go with the business)
  delete from telegram_link_tokens where business_id in (select id from businesses where id not in (14, 15) and owner_id in (select id from owners where email in ('owner-m10@example.com', 'owner-m10-b@example.com')));
  -- 3) the test businesses
  delete from businesses where id not in (14, 15) and owner_id in (select id from owners where email in ('owner-m10@example.com', 'owner-m10-b@example.com'));
  -- 4) the test owners
  delete from owners where email in ('owner-m10@example.com', 'owner-m10-b@example.com');
  ```
  Afterwards set `TELEGRAM_POLLING_ENABLED=false` in `.env` and put the production bot token back if you swapped it.
- Your own owner account, once. Sign up with a password typed hidden, so it stays out of the shell history, then give the two prototype businesses to that owner with the SQL below (run it yourself, in the Supabase SQL Editor; it only touches rows whose `owner_id` is still empty). At M11 remember to set this owner to the paid plan, because businesses with an owner stop counting as "no owner means paid" (decision 32):
  ```powershell
  $pw = Read-Host "Password" -AsSecureString
  $plain = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($pw))
  $body = @{ email = "your-real-email@example.com"; password = $plain } | ConvertTo-Json
  Invoke-RestMethod -Method Post -Uri "$base/api/auth/signup" -ContentType "application/json" -Body $body | Out-Null
  ```
  ```sql
  update businesses
     set owner_id = (select id from owners where email = 'your-real-email@example.com')
   where id in (14, 15) and owner_id is null;

  select id, business_name, owner_id from businesses where id in (14, 15);
  ```
- Run tests: `cd backend; .\mvnw.cmd test`. Docker Desktop must be running (repository tests start a throwaway PostgreSQL with Testcontainers). Tests use dummy database settings and never touch Supabase. The tests that need Docker are the `*DatabaseTest`, `Schema*Test`, `Jdbc*Test` and repository tests; CI runs them, and so should you only if you want to (do not mix two `-Dtest` options in one command: the last one wins and silently runs the Docker tests too). `RepositoryQueriesBootTest` needs no Docker and checks that every repository query is valid for Hibernate.
- Live SerpApi test (optional, makes one real search, never runs by default or in CI). In a PowerShell window, set the three variables for that session only, run the test, then clear them:
  ```powershell
  $env:RUN_LIVE_TESTS = "true"
  $env:SERPAPI_KEY = "<your SerpApi key>"
  $env:LIVE_PLACE_ID = "<a Google place id>"
  cd backend
  .\mvnw.cmd test "-Dtest=SerpApiLiveTest"
  Remove-Item Env:RUN_LIVE_TESTS, Env:SERPAPI_KEY, Env:LIVE_PLACE_ID
  ```
  It checks that there is at least one review and that every review has an id and a rating from 1 to 5. It prints only the number of reviews. Never put the key in a file that is committed (code, tests, `application.yml`, `.env.example`).
- Live place search test (optional, makes one real search, never runs by default or in CI). Same way: set the variables for that session only, run the test, then clear them. `LIVE_QUERY` is the text to search for:
  ```powershell
  $env:RUN_LIVE_TESTS = "true"
  $env:SERPAPI_KEY = "<your SerpApi key>"
  $env:LIVE_QUERY = "<a restaurant name and city>"
  cd backend
  .\mvnw.cmd test "-Dtest=PlaceSearchLiveTest"
  Remove-Item Env:RUN_LIVE_TESTS, Env:SERPAPI_KEY, Env:LIVE_QUERY
  ```
  It checks that there are 1 to 5 places and that every place has a place id. It prints only the number of places, never a title, address or place id. Never put the key in a file that is committed.
- Live Groq test (optional, makes one real chat completion with a made-up review, never runs by default or in CI). Same way: set the variables for that session only, run the test, then clear them. `GROQ_MODEL` is optional (default `openai/gpt-oss-120b`):
  ```powershell
  $env:RUN_LIVE_TESTS = "true"
  $env:GROQ_API_KEY = "<your Groq key>"
  cd backend
  .\mvnw.cmd test "-Dtest=GroqLiveTest"
  Remove-Item Env:RUN_LIVE_TESTS, Env:GROQ_API_KEY
  ```
  It checks that the answer is not a fallback, the score is from 1 to 10 and the reply is not blank and 600 characters or fewer. It prints only the score and the length of the reply, never the reply text. If it fails, look for the one `WARN` line (it has the reason, such as `HTTP 401` or `invalid JSON`). Never put the key in a file that is committed.
- Live Telegram test (optional, sends one real made-up alert to one chat, never runs by default or in CI). Same way: set the variables for that session only, run the test, then clear them. `LIVE_CHAT_ID` is the chat that gets the message (for example your own chat with the bot; send the bot `/start` first so it may write to you):
  ```powershell
  $env:RUN_LIVE_TESTS = "true"
  $env:TELEGRAM_BOT_TOKEN = "<your bot token>"
  $env:LIVE_CHAT_ID = "<your chat id>"
  cd backend
  .\mvnw.cmd test "-Dtest=TelegramLiveTest"
  Remove-Item Env:RUN_LIVE_TESTS, Env:TELEGRAM_BOT_TOKEN, Env:LIVE_CHAT_ID
  ```
  It passes when Telegram accepts the message and prints only `sent`. If it fails, the error line has the reason (such as `Telegram returned HTTP 403: Forbidden: bot was blocked by the user` or `Bad Request: chat not found`), never the token. Never put the token in a file that is committed.
- Low memory: on this machine the JVM sometimes crashes with "There is insufficient memory for the Java Runtime Environment to continue" (it writes `hs_err_pid*.log` and `replay_pid*.log`; delete them, they are not for git). Closing other heavy programs (browser tabs, extra IDE windows) helps. If it still happens, run Maven with less memory first: `$env:MAVEN_OPTS = "-Xmx384m -XX:TieredStopAtLevel=1 -XX:ReservedCodeCacheSize=48m -XX:+UseSerialGC"`

## Rules for code

- No secrets in the repo. API keys, DB password and bot token come from environment variables. `.env` is git-ignored. Keep `.env.example` current.
- Database changes only through new Flyway migrations. Never edit an applied migration. This includes V3, V4 and V5: Flyway checks every applied file against its checksum, so even a changed comment stops the app from starting.
- Telegram alert is sent first, then the review is saved as alerted. If Telegram fails, the review must stay unalerted so the next run retries it.
- A review never alerts twice: unique `(business_id, review_id)` in the database plus an in-code check.
- External services (SerpApi, Groq, Telegram) sit behind small interfaces so tests use fakes. No real API calls in unit tests.
- Do not log API keys, bot tokens or full review text at INFO level.
- Write tests with the code. Business logic needs unit tests.
- Keep functions small and names clear. Prefer boring, readable code.

## Rules that must never break

1. First run for a new business: only the single newest negative review is alerted; all other fetched reviews are saved as baseline with `alerted=false`.
2. Later runs: alert only reviews not already in the database, rating 3 or less, and dated on or after the business's signup time.
3. One failing business must not stop the run for the other businesses.
