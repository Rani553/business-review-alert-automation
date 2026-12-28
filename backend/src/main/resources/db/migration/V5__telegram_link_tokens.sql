-- V5 (M10): one-time links that connect a Telegram chat to a business.
-- Only the SHA-256 hash of a token is stored (64 lowercase hex characters), never the token.
-- Never edit this file after it has been applied anywhere: Flyway checks every applied
-- migration against its checksum, and even a changed comment makes the app refuse to start.
create table telegram_link_tokens (
    id          serial primary key,
    business_id integer     not null references businesses (id) on delete cascade,
    token_hash  text        not null,
    created_at  timestamptz not null default now(),
    expires_at  timestamptz not null,
    used_at     timestamptz null,
    constraint telegram_link_tokens_hash_unique unique (token_hash),
    constraint telegram_link_tokens_hash_format check (token_hash ~ '^[0-9a-f]{64}$')
);

-- At most one open (unused) link per business: a new link replaces the old one, also under a race.
create unique index telegram_link_tokens_one_open_per_business
    on telegram_link_tokens (business_id) where used_at is null;

-- Decision 17: Supabase RLS on, no policies.
alter table telegram_link_tokens enable row level security;
