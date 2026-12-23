# M4: Groq reply suggester

Goal: for one review, get a severity score and a suggested owner reply from Groq. If Groq fails, return a fallback instead of throwing. Tested with fake HTTP; no real call in the normal test run.

Start only after M3 is merged. Branch `m4-groq-reply` from `main`.

## Tasks

1. Record `ReviewAnalysis` (package `ai`): `severityScore` (int, 1 to 10), `suggestedReply` (String, null when fallback), `fallback` (boolean).
2. Interface `ReplySuggester`: `ReviewAnalysis analyze(String businessName, ReviewData review)`. It never throws for provider problems; it returns a fallback.
3. `GroqReplySuggester` with Spring `RestClient`.
   - POST `{baseUrl}/chat/completions` (default base `https://api.groq.com/openai/v1`), header `Authorization: Bearer <GROQ_API_KEY>`, model from `GROQ_MODEL` (default `openai/gpt-oss-120b`), temperature 0.3, timeout 20 s.
   - System prompt: you write a short, polite reply that a business owner can post under a Google review; reply in the same language as the review (English, Hindi or Hinglish); at most 60 words; apologise for negative experiences and invite the customer to contact the business directly; never promise refunds or compensation; never invent facts that are not in the review; never say you are an AI. Answer with JSON only: `{"severity_score": <1-10>, "suggested_reply": "<text>"}`.
   - User message: business name, star rating, review text cut to 1500 characters. If the text is empty, send `(no text, rating only)`.
4. Parsing: remove code fences, take the text from the first `{` to the last `}`, parse JSON. Clamp `severity_score` to 1..10. Trim the reply and cut it to 600 characters. A missing field means fallback.
5. Fallback (HTTP error, timeout, bad JSON, missing fields): `severityScore` from stars (1 gives 9, 2 gives 7, 3 gives 5, 4 or 5 gives 1), `suggestedReply` null, `fallback` true. Log a warning without the review text.
6. Configuration properties from environment variables. `GROQ_API_KEY` is only required when the suggester is used.
7. Never log the API key, the prompt or the review text.

## Tests (no network)

- Good JSON response gives the right score and reply, `fallback` false.
- JSON wrapped in code fences, and JSON with text before and after it, both parse.
- Invalid JSON, missing `suggested_reply`, HTTP 404, HTTP 500, and a timeout all return a fallback.
- `severity_score` 15 becomes 10; 0 becomes 1.
- Empty review text: the request body contains `(no text`.
- A 3000 character review is cut to 1500 characters in the request.
- The request has the `Authorization` header and the configured model name.
- Optional live test, disabled unless `RUN_LIVE_TESTS=true`.

## Done when

- [ ] All tests pass without network and without `GROQ_API_KEY`
- [ ] No key, prompt or review text in logs
- [ ] Only the `ai` package and config changed
- [ ] Report which items pass and which do not

## Not in M4

Telegram, saving, scheduler.
