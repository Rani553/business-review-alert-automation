-- V3 (M8): owners can sign up, and a business can belong to an owner.

create table owners (
    id            serial primary key,
    email         text not null,
    password_hash text not null,
    created_at    timestamptz not null default now(),
    constraint owners_email_unique unique (email),
    constraint owners_email_lowercase check (email = lower(email))
);

-- Nullable: the prototype businesses have no owner until their owner signs up (decision 32).
alter table businesses add column owner_id integer null references owners (id);
create index businesses_owner_id_idx on businesses (owner_id);

-- Decision 17: this table holds password hashes, so Supabase RLS is on, with no policies.
alter table owners enable row level security;
