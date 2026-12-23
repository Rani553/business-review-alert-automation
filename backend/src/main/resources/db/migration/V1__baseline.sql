-- Baseline: matches the tables that already exist on Supabase.
-- On Supabase, Flyway baselines at version 1 and does not run this file.
-- On an empty database (tests) it creates the tables.

create table businesses (
    id               serial primary key,
    business_name    text not null,
    maps_url         text not null,
    telegram_chat_id text not null,
    email            text,
    status           text default 'active',
    created_at       timestamp default now()
);

create table reviews (
    id              serial primary key,
    business_id     integer references businesses (id),
    reviewer_name   text,
    review_text     text not null,
    star_rating     integer,
    sentiment       text,
    severity_score  integer,
    suggested_reply text,
    alerted         boolean default false,
    created_at      timestamp default now(),
    review_id       text,
    constraint unique_business_review unique (business_id, review_id)
);

-- Exists in the real database. Dropped again in V2 (M6), see decision 38.
create unique index reviews_review_id_idx on reviews (review_id);

alter table businesses enable row level security;
alter table reviews enable row level security;
